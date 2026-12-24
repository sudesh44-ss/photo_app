package com.example.photo.ui.screens.player

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.layout.ContentScale
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.content.ContextCompat
import androidx.core.util.Consumer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.RepeatOne
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.ScreenLockRotation
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.example.photo.engine.security.findFragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.R
import com.example.photo.data.MediaRepository
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.cloud.CloudMediaAuthRegistry
import com.example.photo.engine.db.dao.VideoProgressDao
import com.example.photo.engine.db.dao.VideoProgressEntity
import com.example.photo.engine.player.CaptionPipelineStage
import com.example.photo.engine.player.CaptionProgressState
import com.example.photo.engine.player.CaptionSpeechLanguage
import com.example.photo.engine.player.CloudVideoDataSourceFactory
import com.example.photo.engine.player.DubCue
import com.example.photo.engine.player.DubVoiceGender
import com.example.photo.engine.player.LocalIsInPictureInPictureMode
import com.example.photo.engine.player.PipController
import com.example.photo.engine.player.DubbedAudioMixer
import com.example.photo.engine.player.DubbingProgressState
import com.example.photo.engine.player.GlimpsePlaybackService
import com.example.photo.engine.player.LiveAudioDubbingEngine
import com.example.photo.engine.extensions.ExtensionPackManager
import com.example.photo.engine.extensions.LocalEpisodeGrouper
import com.example.photo.engine.extensions.VideoTitleExtensionService
import com.example.photo.engine.player.MediaTitleArtResolver
import com.example.photo.engine.player.MediaTrackChoice
import com.example.photo.engine.player.ResolvedMediaTitleArt
import com.example.photo.engine.player.PlayerVerticalGestureZone
import com.example.photo.engine.player.RealVideoQualitySurface
import com.example.photo.engine.player.SeriesEpisodeIndexer
import com.example.photo.engine.player.SeriesEpisodeItem
import com.example.photo.engine.player.SeriesGroup
import com.example.photo.engine.player.SleepTimerMode
import com.example.photo.engine.player.SmartVocalCaptionEngine
import com.example.photo.engine.player.SubtitleCue
import com.example.photo.engine.player.SubtitleCueUtils
import com.example.photo.engine.player.SubtitleTextSize
import androidx.compose.foundation.Image
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.graphics.asImageBitmap
import com.example.photo.engine.db.PhotoDatabaseHelper
import com.example.photo.engine.db.dao.VideoBookmarkDao
import com.example.photo.engine.db.dao.VideoBookmarkEntity
import com.example.photo.engine.ingestion.InstantMediaSyncEngine
import com.example.photo.engine.ingestion.MediaRenameRepository
import com.example.photo.engine.player.AbLoopRange
import com.example.photo.engine.player.DoubleTapZone
import com.example.photo.engine.player.LoopAndBookmarksController
import com.example.photo.engine.player.PlayerLifecycleManager
import com.example.photo.engine.player.SharpFrameCaptureResult
import com.example.photo.engine.player.SharpFrameExtractor
import com.example.photo.engine.player.SilenceInterval
import com.example.photo.engine.player.SilenceSkipProcessor
import com.example.photo.engine.player.SmartAudioEnhancer
import com.example.photo.engine.player.SmartAudioEnhancerState
import com.example.photo.engine.player.VideoLutEffectsEngine
import com.example.photo.engine.player.VideoLutPreset
import com.example.photo.engine.player.SyncedSubtitleTranslator
import com.example.photo.engine.player.UniversalPlayerFactory
import com.example.photo.engine.player.VideoAspectOption
import com.example.photo.engine.player.VideoAudioModeController
import com.example.photo.engine.player.VideoAutoRotateController
import com.example.photo.engine.player.VideoCaptionEngine
import com.example.photo.engine.player.VideoOrientationPolicy
import com.example.photo.engine.player.VideoSensorOrientation
import com.example.photo.engine.player.VideoChapter
import com.example.photo.engine.player.VideoChapterMath
import com.example.photo.engine.player.VideoChapterRepository
import com.example.photo.engine.player.VideoDecoderMode
import com.example.photo.engine.player.VideoLoopMode
import com.example.photo.engine.player.VideoQualityController
import com.example.photo.engine.player.VideoQualityEngine
import com.example.photo.engine.player.VideoQualityOption
import com.example.photo.engine.player.WatchQualityChoice
import com.example.photo.engine.player.WatchQualityEntry
import com.example.photo.engine.player.VideoScrubThumbnailProvider
import com.example.photo.ui.theme.AppIcons
import com.example.photo.ui.theme.AppRadii
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class PlayerOverlaySheet {
    NONE, MORE, QUALITY, SPEED, ASPECT, TRACKS, SLEEP, INFO, CHAPTERS, EPISODES, LUT, DIGEST, WATERMARK
}

@Stable
private class VideoPlayerChromeState(
    initialInPip: Boolean,
    initialLandscape: Boolean,
    initialSensorOrientation: VideoSensorOrientation,
    initialBoostedVolumeFraction: Float
) {
    var activeSheet by mutableStateOf(PlayerOverlaySheet.NONE)
    var controlsVisible by mutableStateOf(true)
    var controlsResetToken by mutableIntStateOf(0)
    var isIntroMetadataVisible by mutableStateOf(true)
    var isIdlePauseOverlayVisible by mutableStateOf(false)
    var lastInteractionTimestampMs by mutableLongStateOf(0L)
    var isLocked by mutableStateOf(false)
    var showUnlockPill by mutableStateOf(false)
    var unlockPillToken by mutableIntStateOf(0)
    var isSafeViewLocked by mutableStateOf(false)
    var safeViewRevealToken by mutableIntStateOf(0)
    var showSafeViewBackPrompt by mutableStateOf(false)
    var isAudioOnlyMode by mutableStateOf(false)
    var isInPip by mutableStateOf(initialInPip)

    var playbackSpeed by mutableFloatStateOf(1.0f)
    var isLongPressBoosted by mutableStateOf(false)
    var speedBeforeBoost by mutableFloatStateOf(1.0f)

    var aspectOption by mutableStateOf(VideoAspectOption.FIT)
    var zoomScale by mutableFloatStateOf(UniversalPlayerFactory.MIN_VIDEO_ZOOM)
    var virtualZoomScale by mutableFloatStateOf(UniversalPlayerFactory.MIN_VIDEO_ZOOM)
    var panX by mutableFloatStateOf(0f)
    var panY by mutableFloatStateOf(0f)
    var isPinchingOrDragging by mutableStateOf(false)
    var viewportSize by mutableStateOf(IntSize.Zero)
    var showZoomedToFillBadge by mutableStateOf(false)
    var zoomFillBadgeToken by mutableIntStateOf(0)

    var isLandscape by mutableStateOf(initialLandscape)
    var isOrientationLocked by mutableStateOf(false)
    var lastStableSensorOrientation by mutableStateOf(initialSensorOrientation)
    var showManualRotatePrompt by mutableStateOf(false)
    var manualRotatePromptTarget by mutableStateOf(VideoSensorOrientation.LANDSCAPE)
    var manualRotatePromptToken by mutableIntStateOf(0)
    var playerContainerWindowRect by mutableStateOf<android.graphics.Rect?>(null)
    var videoSurfaceBounds by mutableStateOf<android.graphics.Rect?>(null)

    var isScrubbing by mutableStateOf(false)
    var scrubPreviewMs by mutableLongStateOf(0L)
    var scrubThumbCenterX by mutableFloatStateOf(0f)
    var isFineScrubbing by mutableStateOf(false)
    var seekBarOffsetInRowX by mutableFloatStateOf(0f)
    var bottomControlsWidthPx by mutableFloatStateOf(1f)
    var showRemainingTime by mutableStateOf(false)

    var seekIndicatorText by mutableStateOf<String?>(null)
    var seekIndicatorToken by mutableIntStateOf(0)
    var seekIndicatorCumulativeSec by mutableIntStateOf(0)
    var seekIndicatorIsForward by mutableStateOf(false)
    var playerHudState by mutableStateOf<PlayerBrightnessVolumeHudState?>(null)
    var isPlayerHudVisible by mutableStateOf(false)
    var isDraggingHud by mutableStateOf(false)
    var hudReleaseToken by mutableIntStateOf(0)
    var boostedVolumeFraction by mutableFloatStateOf(initialBoostedVolumeFraction)

    var loopMode by mutableStateOf(VideoLoopMode.OFF)
    var sleepTimerMode by mutableStateOf(SleepTimerMode.OFF)
    var sleepRemainingSeconds by mutableIntStateOf(0)
    var sleepSelectedMinutes by mutableIntStateOf(0)
    var sleepTimerToken by mutableIntStateOf(0)
    var autoplayCountdownSec by mutableStateOf<Int?>(null)
    var isOnTheGoMode by mutableStateOf(false)
    var subtitleTextSize by mutableStateOf(SubtitleTextSize.NORMAL)

    var showMoreVideosOverlay by mutableStateOf(false)
    var showAddBookmarkDialog by mutableStateOf(false)
    var bookmarkDraftNote by mutableStateOf("")
    var bookmarkPendingTsMs by mutableLongStateOf(0L)
    var showRenameVideoDialog by mutableStateOf(false)
    var pendingVideoRenameBase by mutableStateOf<String?>(null)
    var statusToastText by mutableStateOf<String?>(null)
    var statusToastToken by mutableIntStateOf(0)

    var sharpFrameCaptureInProgress by mutableStateOf(false)
    var sharpFrameToast by mutableStateOf<SharpFrameCaptureResult?>(null)
    var isExportingLutVideo by mutableStateOf(false)
    var nightModeEnabled by mutableStateOf(false)
    var voiceBoostEnabled by mutableStateOf(false)
    var skipSilencesEnabled by mutableStateOf(false)
    var audioTracks by mutableStateOf<List<MediaTrackChoice>>(emptyList())
    var subtitleTracks by mutableStateOf<List<MediaTrackChoice>>(emptyList())
    var tracksFocusSection by mutableStateOf(AudioSubtitlesFocusSection.AUDIO)
    var decoderMode by mutableStateOf(VideoDecoderMode.AUTO)
    var pendingDecoderRestorePosMs by mutableLongStateOf(-1L)
    var pendingDecoderRestorePlaying by mutableStateOf<Boolean?>(null)
    var playerViewRef by mutableStateOf<PlayerView?>(null)

    fun showStatusToast(msg: String) {
        statusToastText = msg
        statusToastToken += 1
    }

    fun markPlayerInteraction() {
        isIdlePauseOverlayVisible = false
        lastInteractionTimestampMs += 1L
    }

    fun resetZoomTransform() {
        isPinchingOrDragging = false
        zoomScale = UniversalPlayerFactory.MIN_VIDEO_ZOOM
        virtualZoomScale = UniversalPlayerFactory.MIN_VIDEO_ZOOM
        panX = 0f
        panY = 0f
        showZoomedToFillBadge = false
    }

    fun applyOrientation(activity: Activity?, reqOrientation: Int, targetLandscape: Boolean) {
        isLandscape = targetLandscape
        activity?.requestedOrientation = reqOrientation
    }
}

/**
 * Universal Glimpse Pro Video Player (Media3 ExoPlayer + Jellyfin FFmpeg extension)
 * styled in pure AMOLED `#000000` + Frosted Liquid Glass with gesture brightness/volume,
 * pinch zoom, aspect ratio switcher, `0.25x..3.0x` + long-press `2.0x` boost,
 * track selector, rotation lock, screen lock, and PiP support.
 */
@OptIn(UnstableApi::class, ExperimentalLayoutApi::class)
@Composable
fun VideoPlayerScreen(
    videoUriString: String,
    title: String,
    filePath: String = "",
    initialDurationMs: Long = 0L,
    sizeBytes: Long = 0L,
    playlist: List<VideoMediaItem> = emptyList(),
    cloudOwnerSubId: String? = null,
    cloudMediaId: Long = 0L,
    isPrivateVaultPlayback: Boolean = false,
    videoProgressDao: VideoProgressDao? = null,
    onPipHostStateChanged: (shouldAutoEnter: Boolean, paramsProvider: (() -> PictureInPictureParams)?) -> Unit = { _, _ -> },
    onEditVideoClick: ((uriString: String, title: String, positionMs: Long, durationMs: Long) -> Unit)? = null,
    onWatermarkSaved: ((uri: Uri, overwroteOriginal: Boolean) -> Unit)? = null,
    onHideVideo: ((uriString: String, title: String, filePath: String, durationMs: Long, sizeBytes: Long) -> Unit)? = null,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findFragmentActivity() ?: (context as? Activity) }
    val componentActivity = activity as? ComponentActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val repository = remember { MediaRepository.getInstance(context) }
    val resolvedProgressDao = videoProgressDao ?: remember { repository.videoProgressDao }
    val userPrefs = remember { repository.userPreferencesRepository }
    val appPrefs = remember { com.example.photo.data.AppPreferences(context.applicationContext) }

    val autoplayEnabled by userPrefs.videoAutoplayEnabledFlow.collectAsState(initial = true)
    val safeViewLockFeatureEnabled by userPrefs.safeViewLockEnabledFlow.collectAsState(initial = false)
    val ambientLightEffectEnabled by userPrefs.ambientLightEffectEnabledFlow.collectAsState(initial = true)
    val neonHeartRippleEnabled by userPrefs.neonHeartRippleEnabledFlow.collectAsState(initial = true)
    var videoHeartBurstToken by remember { mutableIntStateOf(0) }
    val videoHeartCollectorState = com.example.photo.ui.screens.viewer.rememberHeartCollectorState()
    val autoSkipIntroOutro by appPrefs.autoSkipIntroOutro.collectAsState(initial = false)
    val autoSkipSponsors by appPrefs.autoSkipSponsors.collectAsState(initial = false)
    val favoriteVideoUris by userPrefs.favoriteVideoUrisFlow.collectAsState(initial = emptySet())
    val savedVideoUris by userPrefs.savedVideoUrisFlow.collectAsState(initial = emptySet())

    val effectivePlaylist = remember(playlist, videoUriString, title) {
        if (playlist.isNotEmpty()) playlist
        else {
            val parsedUri = Uri.parse(videoUriString)
            val fallbackId = runCatching { android.content.ContentUris.parseId(parsedUri) }
                .getOrNull()?.takeIf { it > 0L }
                ?: videoUriString.hashCode().toLong()
            listOf(
                VideoMediaItem(
                    id = fallbackId,
                    uri = parsedUri,
                    filePath = filePath,
                    filename = title,
                    durationMs = initialDurationMs,
                    sizeBytes = sizeBytes,
                    width = 0,
                    height = 0,
                    dateAdded = 0L,
                    bucketName = null
                )
            )
        }
    }
    val startIndex = remember(effectivePlaylist, videoUriString) {
        effectivePlaylist.indexOfFirst { it.uri.toString() == videoUriString }.takeIf { it >= 0 } ?: 0
    }
    val initialResumeMs = remember(effectivePlaylist, startIndex, resolvedProgressDao, isPrivateVaultPlayback) {
        if (isPrivateVaultPlayback) return@remember null
        val firstUri = effectivePlaylist.getOrNull(startIndex)?.uri?.toString().orEmpty()
        val cached = resolvedProgressDao.getCachedProgress(firstUri)
        if (VideoProgressEntity.shouldAutoResume(cached)) cached?.lastPositionMs else null
    }
    var currentIndex by remember(effectivePlaylist, startIndex) { mutableIntStateOf(startIndex) }
    val dynamicPlaylist = remember(effectivePlaylist) {
        mutableStateListOf<VideoMediaItem>().apply { addAll(effectivePlaylist) }
    }
    val allDeviceVideos by repository.activeVideos.collectAsState(initial = emptyList())
    var renamedTitlesByUri by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var renamedPathsByUri by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val currentVideo = dynamicPlaylist.getOrElse(currentIndex) { effectivePlaylist.first() }
    val activeUri = currentVideo.uri
    val activeTitle = renamedTitlesByUri[activeUri.toString()] ?: currentVideo.filename
    val activeFilePath = renamedPathsByUri[activeUri.toString()] ?: currentVideo.filePath
    val activeSizeBytes = currentVideo.sizeBytes
    val canRenameVideo = !isPrivateVaultPlayback && cloudOwnerSubId.isNullOrBlank()
    val combinedSeriesPool = remember(dynamicPlaylist.toList(), allDeviceVideos) {
        (allDeviceVideos + dynamicPlaylist).distinctBy { it.uri.toString() }
    }
    var embeddedSeriesMetadata by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(combinedSeriesPool) {
        if (!isPrivateVaultPlayback && cloudOwnerSubId.isNullOrBlank()) {
            val loaded = SeriesEpisodeIndexer.extractEmbeddedTitlesForAnonymousEpisodes(context, combinedSeriesPool)
            if (loaded.isNotEmpty()) {
                embeddedSeriesMetadata = loaded
            }
        }
    }
    val activeSeriesGroup = remember(
        currentVideo.uri,
        currentVideo.filename,
        currentVideo.bucketName,
        combinedSeriesPool,
        embeddedSeriesMetadata
    ) {
        if (isPrivateVaultPlayback || !cloudOwnerSubId.isNullOrBlank()) null
        else SeriesEpisodeIndexer.buildSeriesForVideo(
            activeVideo = currentVideo,
            allDeviceVideos = combinedSeriesPool,
            metadataTitlesByUri = embeddedSeriesMetadata
        )
    }
    val activeSeriesEpisode = remember(activeSeriesGroup, activeUri) {
        activeSeriesGroup?.findEpisode(activeUri.toString())
    }
    val nextSeriesEpisode = remember(activeSeriesGroup, activeUri) {
        activeSeriesGroup?.nextEpisodeAfter(activeUri.toString())
    }
    val prevSeriesEpisode = remember(activeSeriesGroup, activeUri) {
        activeSeriesGroup?.previousEpisodeBefore(activeUri.toString())
    }
    val hasPreviousVideo = prevSeriesEpisode != null || currentIndex > 0
    val hasNextVideo = nextSeriesEpisode != null || currentIndex < dynamicPlaylist.lastIndex
    val hostIsInPip = LocalIsInPictureInPictureMode.current
    val configOrientation = LocalConfiguration.current.orientation
    val ui = remember {
        val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
        val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
        val isLand = configOrientation == Configuration.ORIENTATION_LANDSCAPE
        VideoPlayerChromeState(
            initialInPip = hostIsInPip || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                activity?.isInPictureInPictureMode == true),
            initialLandscape = isLand,
            initialSensorOrientation = if (isLand) {
                VideoSensorOrientation.LANDSCAPE
            } else {
                VideoSensorOrientation.PORTRAIT
            },
            initialBoostedVolumeFraction = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
        )
    }

    val playerBundle = remember(effectivePlaylist, startIndex, cloudOwnerSubId, cloudMediaId, ui.decoderMode) {
        UniversalPlayerFactory.createUniversalPlayerBundle(
            context = context,
            cloudOwnerSubId = cloudOwnerSubId,
            cloudMediaId = cloudMediaId,
            decoderMode = ui.decoderMode
        ).also { bundle ->
            UniversalPlayerFactory.preparePlaylist(
                player = bundle.player,
                entries = effectivePlaylist.map { it.uri to it.filename },
                startIndex = startIndex
            )
            val restorePos = ui.pendingDecoderRestorePosMs
            val restorePlay = ui.pendingDecoderRestorePlaying
            if (restorePos >= 0L) {
                if (restorePos > 0L) bundle.player.seekTo(restorePos)
                bundle.player.playWhenReady = restorePlay ?: true
                ui.pendingDecoderRestorePosMs = -1L
                ui.pendingDecoderRestorePlaying = null
            } else if (initialResumeMs != null && initialResumeMs > 0L) {
                bundle.player.seekTo(initialResumeMs)
            }
        }
    }
    val exoPlayer = playerBundle.player
    val audioDelayProcessor = playerBundle.delayProcessor
    val cloudDataSourceFactory = playerBundle.cloudDataSourceFactory
    val trackSelector = playerBundle.trackSelector

    var isPlaying by remember { mutableStateOf(true) }
    var pausedAtWallClockMs by remember { mutableLongStateOf(0L) }
    var showAutoRewindToast by remember { mutableStateOf(false) }
    LaunchedEffect(showAutoRewindToast) {
        if (showAutoRewindToast) {
            kotlinx.coroutines.delay(2_200L)
            showAutoRewindToast = false
        }
    }
    var isBuffering by remember { mutableStateOf(true) }
    var isEnded by remember { mutableStateOf(false) }
    var playbackError by remember(currentIndex, activeUri, ui.decoderMode) { mutableStateOf<String?>(null) }
    var autoSwFallbackAttempted by remember(currentIndex, activeUri) { mutableStateOf(false) }
    var cloudRecoveryAttempted by remember(currentIndex, activeUri) { mutableStateOf(false) }
    var resolvedStreamUri by remember(currentIndex, activeUri) { mutableStateOf(activeUri) }
    var durationMs by remember(currentIndex, currentVideo.durationMs) {
        mutableLongStateOf(currentVideo.durationMs.coerceAtLeast(0L))
    }
    var positionMs by remember { mutableLongStateOf(initialResumeMs ?: 0L) }
    var resumedFromToastMs by remember { mutableStateOf(initialResumeMs) }
    var resumedToastToken by remember { mutableIntStateOf(if (initialResumeMs != null) 1 else 0) }
    var autoResumedIndices by remember(effectivePlaylist, startIndex) {
        mutableStateOf(if (initialResumeMs != null) setOf(startIndex) else emptySet())
    }
    var resumeCheckedIndex by remember(effectivePlaylist, startIndex) {
        mutableIntStateOf(if (initialResumeMs != null) startIndex else -1)
    }
    var hasAdvancedPlayback by remember(currentIndex) { mutableStateOf(initialResumeMs != null) }
    var clearedByStartOver by remember(currentIndex) { mutableStateOf(false) }

    val smartAudioEnhancer = remember { SmartAudioEnhancer() }

    // Batch 2 Video Study & LUT States
    var silentIntervals by remember(activeUri) { mutableStateOf<List<SilenceInterval>>(emptyList()) }
    var isCurrentlySkippingSilence by remember { mutableStateOf(false) }
    var abLoopRange by remember(activeUri) { mutableStateOf(AbLoopRange()) }
    val bookmarkDao = remember(context) { VideoBookmarkDao(PhotoDatabaseHelper.getInstance(context).writableDatabase) }
    var videoBookmarks by remember(activeUri) { mutableStateOf<List<VideoBookmarkEntity>>(emptyList()) }
    var selectedLutPreset by remember(activeUri) { mutableStateOf(VideoLutPreset.ORIGINAL) }

    var videoWidth by remember(currentIndex) { mutableIntStateOf(currentVideo.width) }
    var videoHeight by remember(currentIndex) { mutableIntStateOf(currentVideo.height) }
    val isPortraitVideo = videoHeight > videoWidth && videoWidth > 0

    val scrubThumbnailProvider = remember(activeUri, activeFilePath, durationMs) {
        VideoScrubThumbnailProvider(
            context = context,
            videoUri = activeUri,
            filePath = activeFilePath,
            durationMs = durationMs,
            isPortraitVideo = isPortraitVideo
        )
    }
    val scrubRevision by scrubThumbnailProvider.revision.collectAsState()

    LaunchedEffect(scrubThumbnailProvider, durationMs) {
        if (durationMs > 0L) {
            scrubThumbnailProvider.startExtraction(this)
        }
    }
    DisposableEffect(scrubThumbnailProvider) {
        onDispose { scrubThumbnailProvider.cancel() }
    }

    var sampleMimeType by remember(currentIndex) { mutableStateOf<String?>(null) }
    var codecsString by remember(currentIndex) { mutableStateOf<String?>(null) }
    var videoFrameRate by remember(currentIndex) { mutableFloatStateOf(0f) }
    var idlePrivateNote by remember(activeUri) { mutableStateOf<String?>(null) }
    val tmdbReadToken by appPrefs.tmdbReadToken.collectAsState()
    val fanartApiKey by appPrefs.fanartApiKey.collectAsState()
    var resolvedTitleArt by remember(activeUri, activeTitle) {
        mutableStateOf<ResolvedMediaTitleArt?>(null)
    }
    LaunchedEffect(activeUri, activeTitle, tmdbReadToken, fanartApiKey) {
        idlePrivateNote = withContext(Dispatchers.IO) {
            runCatching {
                repository.mediaAnnotationDao.getAnnotation("video_$activeUri")?.noteText?.takeIf { it.isNotBlank() }
            }.getOrNull()
        }
        resolvedTitleArt = runCatching {
            MediaTitleArtResolver.resolveOrFetch(
                context = context,
                rawTitleOrFilename = activeTitle,
                videoUri = activeUri,
                filePath = activeFilePath,
                folderName = currentVideo.bucketName,
                appPrefs = appPrefs,
                tmdbToken = tmdbReadToken,
                fanartApiKey = fanartApiKey
            )
        }.getOrNull()
    }
    LaunchedEffect(activeUri, activeTitle, isPrivateVaultPlayback) {
        if (!isPrivateVaultPlayback) {
            val artistLabel = currentVideo.bucketName?.takeIf { it.isNotBlank() } ?: "Glimpse Video"
            val (artFile, _) = withContext(Dispatchers.IO) {
                com.example.photo.engine.player.MediaSessionMetadataHelper.extractAndCacheArtwork(
                    context = context,
                    mediaUri = activeUri
                )
            }
            com.example.photo.engine.player.NanoPlaybackStateStore.updateActiveTrack(
                context = context,
                uriString = activeUri.toString(),
                title = activeTitle,
                artist = artistLabel,
                durationMs = durationMs.coerceAtLeast(currentVideo.durationMs),
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                isPlaying = exoPlayer.playWhenReady || exoPlayer.isPlaying,
                artworkFilePath = artFile?.absolutePath,
                sourceLabel = "Video Audio"
            )
            GlimpsePlaybackService.startWithPlayer(
                context = context,
                player = exoPlayer,
                title = activeTitle,
                artist = artistLabel,
                uriString = activeUri.toString(),
                durationMs = durationMs.coerceAtLeast(currentVideo.durationMs)
            )
            com.example.photo.widget.NanoMusicWidgetUpdater.requestUpdate(context)
        }
    }
    var selectedQuality by remember(currentIndex) { mutableStateOf(VideoQualityOption.AUTO) }
    var selectedWatchQualityChoice by remember(currentIndex) { mutableStateOf(WatchQualityChoice.AUTO) }
    var fullscreenProxyProgress by remember(currentIndex) { mutableStateOf<Float?>(null) }
    var fullscreenProxyTargetLabel by remember(currentIndex) { mutableStateOf<String?>(null) }
    var fullscreenProxyError by remember(currentIndex) { mutableStateOf<String?>(null) }
    var fullscreenProxyJob by remember { mutableStateOf<Job?>(null) }
    var activeFullscreenProxyUri by remember(currentIndex) { mutableStateOf<Uri?>(null) }
    var availableTrackShortEdges by remember(currentIndex) { mutableStateOf<List<Int>>(emptyList()) }
    var downscaleBlurRadiusPx by remember(currentIndex) { mutableFloatStateOf(0f) }
    var activeBufferSize by remember(currentIndex) { mutableStateOf(0 to 0) }
    var cloudQualityTagFallbackUsed by remember(currentIndex, activeUri) { mutableStateOf(false) }
    LaunchedEffect(configOrientation) {
        ui.isLandscape = configOrientation == Configuration.ORIENTATION_LANDSCAPE
        ui.resetZoomTransform()
        ui.isPinchingOrDragging = false
        ui.isDraggingHud = false
        ui.playerViewRef?.requestLayout()
    }
    val autoRotateVideoEnabled by appPrefs.videoAutoRotateEnabled.collectAsState()

    val applyOrientation: (Int, Boolean) -> Unit = { reqOrientation, targetLandscape ->
        ui.applyOrientation(activity, reqOrientation, targetLandscape)
    }

    LaunchedEffect(ui.showManualRotatePrompt, ui.manualRotatePromptToken) {
        if (ui.showManualRotatePrompt) {
            delay(VideoOrientationPolicy.MANUAL_ROTATE_PROMPT_DURATION_MS)
            ui.showManualRotatePrompt = false
        }
    }

    val latestIsLandscape by rememberUpdatedState(ui.isLandscape)
    val latestAutoRotateEnabled by rememberUpdatedState(autoRotateVideoEnabled)
    val latestIsOrientationLocked by rememberUpdatedState(ui.isOrientationLocked)
    val latestIsSafeViewLocked by rememberUpdatedState(ui.isSafeViewLocked)
    val latestIsInPip by rememberUpdatedState(ui.isInPip)

    val sensorAutoRotateController = remember(context) {
        VideoAutoRotateController(context) { target ->
            ui.lastStableSensorOrientation = target
            if (latestIsInPip || latestIsSafeViewLocked || latestIsOrientationLocked) {
                return@VideoAutoRotateController
            }
            if (latestAutoRotateEnabled) {
                ui.showManualRotatePrompt = false
                applyOrientation(target.toRequestedOrientation(), target.isLandscapeZone())
            } else if (target.isLandscapeZone() != latestIsLandscape) {
                ui.manualRotatePromptTarget = target
                ui.showManualRotatePrompt = true
                ui.manualRotatePromptToken += 1
            }
        }
    }

    DisposableEffect(sensorAutoRotateController, ui.isInPip, ui.isSafeViewLocked, ui.isOrientationLocked) {
        if (!ui.isInPip && !ui.isSafeViewLocked && !ui.isOrientationLocked) {
            sensorAutoRotateController.start()
        } else {
            sensorAutoRotateController.stop()
        }
        onDispose {
            sensorAutoRotateController.stop()
        }
    }

    val fillScale = remember(videoWidth, videoHeight, ui.viewportSize) {
        UniversalPlayerFactory.computeFillScale(
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            viewportWidthPx = ui.viewportSize.width.toFloat(),
            viewportHeightPx = ui.viewportSize.height.toFloat()
        )
    }

    val animatedZoomScale by animateFloatAsState(
        targetValue = ui.zoomScale,
        animationSpec = if (ui.isPinchingOrDragging) {
            snap()
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
        },
        label = "videoZoomScale"
    )
    val animatedPanX by animateFloatAsState(
        targetValue = ui.panX,
        animationSpec = if (ui.isPinchingOrDragging) {
            snap()
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
        },
        label = "videoPanX"
    )
    val animatedPanY by animateFloatAsState(
        targetValue = ui.panY,
        animationSpec = if (ui.isPinchingOrDragging) {
            snap()
        } else {
            spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
        },
        label = "videoPanY"
    )

    val resetZoomTransform: () -> Unit = {
        ui.resetZoomTransform()
    }

    LaunchedEffect(currentIndex) {
        resetZoomTransform()
    }
    LaunchedEffect(ui.isAudioOnlyMode, exoPlayer) {
        if (ui.isAudioOnlyMode) resetZoomTransform()
        VideoAudioModeController.applyAudioOnlyTrackMode(exoPlayer, ui.isAudioOnlyMode)
        if (!ui.isAudioOnlyMode) {
            ui.playerViewRef?.let { view ->
                if (view.player !== exoPlayer) view.player = exoPlayer
            }
        }
    }
    LaunchedEffect(ui.showZoomedToFillBadge, ui.zoomFillBadgeToken) {
        if (ui.showZoomedToFillBadge) {
            delay(1600L)
            ui.showZoomedToFillBadge = false
        }
    }

    // VLC + YouTube Pro Playback Suite states
    var audioSessionId by remember { mutableIntStateOf(exoPlayer.audioSessionId) }
    var loudnessEnhancer by remember { mutableStateOf<LoudnessEnhancer?>(null) }
    val videoChapterRepository = remember { VideoChapterRepository(context, repository.videoChapterDao) }
    var videoChapters by remember(currentIndex, activeUri) { mutableStateOf<List<VideoChapter>>(emptyList()) }
    var skipSegments by remember(currentIndex, activeUri) {
        mutableStateOf<List<com.example.photo.engine.player.VideoSkipSegment>>(emptyList())
    }
    var dismissedSkipKeys by remember(currentIndex, activeUri) { mutableStateOf(emptySet<String>()) }
    var autoSkippedKeys by remember(currentIndex, activeUri) { mutableStateOf(emptySet<String>()) }
    var isGeneratingChapters by remember(currentIndex, activeUri) { mutableStateOf(false) }
    var loopingChapterIndex by remember(currentIndex, activeUri) { mutableStateOf<Int?>(null) }
    var latestTracksSnapshot by remember(currentIndex, activeUri) { mutableStateOf<Tracks?>(null) }
    var externalSubtitleUri by remember(currentIndex) { mutableStateOf<Uri?>(null) }
    var externalSubtitleName by remember(currentIndex) { mutableStateOf<String?>(null) }
    var audioDelayMs by remember(currentIndex) { mutableLongStateOf(0L) }
    var subtitleDelayMs by remember(currentIndex) { mutableLongStateOf(0L) }
    var aiCaptionCues by remember(currentIndex) { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var loadedExternalCues by remember(currentIndex) { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var isAiCaptionsEnabled by remember(currentIndex) { mutableStateOf(false) }
    var isTranslatedSubtitlesActive by remember(currentIndex) { mutableStateOf(false) }
    var selectedCaptionSpeechLang by remember(currentIndex) { mutableStateOf(CaptionSpeechLanguage.ENGLISH) }
    var sourceTranslateLangCode by remember(currentIndex) { mutableStateOf("auto") }
    var targetTranslateLangCode by remember(currentIndex) { mutableStateOf("ja") }
    var captionProgress by remember(currentIndex) { mutableStateOf(CaptionProgressState()) }
    var captionJob by remember(currentIndex) { mutableStateOf<Job?>(null) }
    var activeAiCueText by remember(currentIndex) { mutableStateOf<String?>(null) }
    var dualSubtitlesEnabled by remember(currentIndex) { mutableStateOf(false) }
    var secondarySubtitleLangCode by remember(currentIndex) { mutableStateOf("hi") }
    var secondarySubtitleCues by remember(currentIndex) { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var isAiDubbingEnabled by remember(currentIndex) { mutableStateOf(false) }
    var dubCues by remember(currentIndex) { mutableStateOf<List<DubCue>>(emptyList()) }
    var dubSourceLangCode by remember(currentIndex) { mutableStateOf("auto") }
    var dubTargetLangCode by remember(currentIndex) { mutableStateOf("hi") }
    var dubVoiceGender by remember(currentIndex) { mutableStateOf(DubVoiceGender.FEMALE) }
    var dubOriginalBgmVolume by remember(currentIndex) { mutableFloatStateOf(DubbedAudioMixer.DEFAULT_ORIGINAL_BGM_VOLUME) }
    var dubProgress by remember(currentIndex) { mutableStateOf(DubbingProgressState()) }
    var dubJob by remember(currentIndex) { mutableStateOf<Job?>(null) }
    val dubMixer = remember { DubbedAudioMixer() }

    DisposableEffect(currentIndex) {
        onDispose {
            captionJob?.cancel()
            dubJob?.cancel()
            dubMixer.reset { vol -> runCatching { exoPlayer.volume = vol } }
        }
    }
    val videoProgressMap by resolvedProgressDao.observeProgressMap().collectAsState()

    val isFavorite = activeUri.toString() in favoriteVideoUris
    val isSaved = activeUri.toString() in savedVideoUris
    var lastObservedFavVideoKey by remember { mutableStateOf(activeUri.toString()) }
    var lastObservedFavVideoState by remember { mutableStateOf(isFavorite) }
    LaunchedEffect(activeUri, isFavorite) {
        val uriKey = activeUri.toString()
        if (lastObservedFavVideoKey == uriKey && !lastObservedFavVideoState && isFavorite) {
            videoHeartBurstToken += 1
        }
        lastObservedFavVideoKey = uriKey
        lastObservedFavVideoState = isFavorite
    }

    val showStatusToast: (String) -> Unit = { msg ->
        ui.showStatusToast(msg)
    }

    val videoRenamePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pendingBase = ui.pendingVideoRenameBase
        ui.pendingVideoRenameBase = null
        if (result.resultCode == Activity.RESULT_OK && pendingBase != null) {
            when (
                val res = repository.renameVideoItem(
                    videoUri = activeUri,
                    currentFilename = activeTitle,
                    filePath = activeFilePath,
                    requestedBaseName = pendingBase,
                    commitAfterPermission = true
                )
            ) {
                is MediaRepository.MediaRenameResult.Success -> {
                    val uriKey = activeUri.toString()
                    val updatedPath = MediaRenameRepository.computeUpdatedFilePath(
                        oldFilePath = activeFilePath,
                        oldFilename = activeTitle,
                        newFilename = res.newFilename
                    )
                    renamedTitlesByUri = renamedTitlesByUri + (uriKey to res.newFilename)
                    if (!updatedPath.isNullOrBlank()) {
                        renamedPathsByUri = renamedPathsByUri + (uriKey to updatedPath)
                    }
                    showStatusToast("Renamed to ${res.newFilename}")
                }
                is MediaRepository.MediaRenameResult.Failed -> {
                    showStatusToast(res.message)
                }
                else -> Unit
            }
        }
    }

    val applyExternalSubtitleToPlayer: (Uri, String, Long) -> Unit = { subUri, subLabel, delayShiftMs ->
        val savedPos = exoPlayer.currentPosition.coerceAtLeast(0L)
        val wasPlaying = exoPlayer.playWhenReady || exoPlayer.isPlaying
        val mime = UniversalPlayerFactory.resolveSubtitleMimeType(subLabel)
        scope.launch {
            val resolvedSubUri = if (delayShiftMs != 0L && (mime == androidx.media3.common.MimeTypes.APPLICATION_SUBRIP || mime == androidx.media3.common.MimeTypes.TEXT_VTT)) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val raw = context.contentResolver.openInputStream(subUri)?.bufferedReader()?.use { it.readText() }
                        if (!raw.isNullOrBlank()) {
                            val shifted = shiftSubtitleTimestamps(raw, delayShiftMs)
                            val ext = if (mime == androidx.media3.common.MimeTypes.TEXT_VTT) "vtt" else "srt"
                            val cacheFile = java.io.File(context.cacheDir, "shifted_sub_${currentIndex}.$ext")
                            cacheFile.writeText(shifted)
                            Uri.fromFile(cacheFile)
                        } else subUri
                    }.getOrDefault(subUri)
                }
            } else {
                subUri
            }
            val subConfig = MediaItem.SubtitleConfiguration.Builder(resolvedSubUri)
                .setMimeType(mime)
                .setLanguage("und")
                .setLabel(subLabel)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            val updatedItem = MediaItem.Builder()
                .setUri(activeUri)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(activeTitle).build())
                .setSubtitleConfigurations(listOf(subConfig))
                .build()
            if (currentIndex in 0 until exoPlayer.mediaItemCount) {
                exoPlayer.replaceMediaItem(currentIndex, updatedItem)
                exoPlayer.seekTo(currentIndex, savedPos)
            } else {
                exoPlayer.setMediaItem(updatedItem, savedPos)
                exoPlayer.prepare()
            }
            exoPlayer.playWhenReady = wasPlaying
            UniversalPlayerFactory.disableTrackType(exoPlayer, C.TRACK_TYPE_TEXT, false)
        }
    }

    val externalSubtitleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { pickedUri ->
        if (pickedUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    pickedUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val displayName = resolveDocumentDisplayName(context, pickedUri) ?: "External Subtitle"
            externalSubtitleUri = pickedUri
            externalSubtitleName = displayName
            isAiCaptionsEnabled = false
            isTranslatedSubtitlesActive = false
            scope.launch {
                val parsed = withContext(Dispatchers.IO) {
                    runCatching {
                        val rawExt = context.contentResolver.openInputStream(pickedUri)?.bufferedReader()?.use { it.readText() }
                        if (!rawExt.isNullOrBlank()) SubtitleCueUtils.parseSrtOrVttCues(rawExt) else emptyList()
                    }.getOrDefault(emptyList())
                }
                if (parsed.isNotEmpty()) {
                    loadedExternalCues = parsed
                }
                applyExternalSubtitleToPlayer(pickedUri, displayName, subtitleDelayMs)
                showStatusToast("Subtitle loaded: $displayName")
            }
        }
    }

    LaunchedEffect(isAiCaptionsEnabled, aiCaptionCues, subtitleDelayMs, isTranslatedSubtitlesActive, isPlaying, ui.isAudioOnlyMode) {
        if (!isAiCaptionsEnabled || aiCaptionCues.isEmpty() || ui.isAudioOnlyMode) {
            activeAiCueText = null
            return@LaunchedEffect
        }
        while (true) {
            val pos = runCatching { exoPlayer.currentPosition }.getOrDefault(positionMs)
            activeAiCueText = SyncedSubtitleTranslator.getSynchronizedCueText(
                cues = aiCaptionCues,
                positionMs = pos,
                subtitleDelayMs = subtitleDelayMs,
                showTranslated = isTranslatedSubtitlesActive
            )
            delay(45L)
        }
    }

    val mediaCaptionKey = remember(resolvedStreamUri, activeTitle, durationMs) {
        "${resolvedStreamUri}_${activeTitle}_${durationMs}"
    }

    LaunchedEffect(isAiDubbingEnabled, dubCues, audioDelayMs, isPlaying, ui.playbackSpeed, dubOriginalBgmVolume) {
        if (!isAiDubbingEnabled) {
            dubMixer.reset { vol -> runCatching { exoPlayer.volume = vol } }
            return@LaunchedEffect
        }
        while (true) {
            val pos = runCatching { exoPlayer.currentPosition }.getOrDefault(positionMs)
            val playingNow = runCatching { exoPlayer.isPlaying }.getOrDefault(isPlaying)
            dubMixer.syncFrame(
                playerPositionMs = pos,
                audioDelayMs = audioDelayMs,
                isPlaying = playingNow,
                playerSpeed = ui.playbackSpeed,
                cues = dubCues,
                originalBgmVolume = dubOriginalBgmVolume,
                onApplyOriginalVideoVolume = { targetVol ->
                    runCatching { exoPlayer.volume = targetVol }
                }
            )
            delay(45L)
        }
    }

    val cancelDubbingJob: () -> Unit = {
        dubJob?.cancel()
        dubJob = null
        dubProgress = DubbingProgressState()
        isAiDubbingEnabled = false
        dubMixer.reset { vol -> runCatching { exoPlayer.volume = vol } }
    }

    val startAiDubbing: (String, String, DubVoiceGender) -> Unit = { srcCode, dstCode, gender ->
        dubJob?.cancel()
        dubSourceLangCode = srcCode
        dubTargetLangCode = dstCode
        dubVoiceGender = gender
        isAiDubbingEnabled = true
        val anchorMs = runCatching { exoPlayer.currentPosition }.getOrDefault(0L)
        val totalDur = runCatching { exoPlayer.duration }.getOrDefault(durationMs).coerceAtLeast(durationMs)
        val existingSource = if (loadedExternalCues.isNotEmpty()) loadedExternalCues else aiCaptionCues
        dubJob = scope.launch {
            val synthesized = LiveAudioDubbingEngine.generateDubbedTrack(
                context = context,
                videoUri = resolvedStreamUri,
                mediaKey = mediaCaptionKey,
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
                showStatusToast("$dstLabel AI Dubbing ready (${synthesized.size} lines)")
            }
        }
    }

    val cancelCaptionJob: () -> Unit = {
        captionJob?.cancel()
        captionJob = null
        captionProgress = CaptionProgressState()
    }

    val startAutoGenerateCaptions: (CaptionSpeechLanguage) -> Unit = { speechLang ->
        captionJob?.cancel()
        selectedCaptionSpeechLang = speechLang
        isAiCaptionsEnabled = true
        isTranslatedSubtitlesActive = false
        UniversalPlayerFactory.disableTrackType(exoPlayer, C.TRACK_TYPE_TEXT, true)
        val anchorMs = runCatching { exoPlayer.currentPosition }.getOrDefault(0L)
        val totalDur = runCatching { exoPlayer.duration }.getOrDefault(durationMs).coerceAtLeast(durationMs)
        captionJob = scope.launch {
            val cues = SmartVocalCaptionEngine.generateSmartCaptions(
                context = context,
                videoUri = resolvedStreamUri,
                mediaKey = mediaCaptionKey,
                speechLanguage = speechLang,
                autoDetectLanguage = false,
                durationMs = totalDur,
                anchorPositionMs = anchorMs,
                onProgress = { progress -> captionProgress = progress },
                onIncrementalCues = { partial -> aiCaptionCues = partial }
            )
            if (cues.isNotEmpty()) {
                aiCaptionCues = cues
                showStatusToast("${speechLang.shortLabel} captions ready (${cues.size} lines)")
            }
        }
    }

    val startTranslateSubtitles: (String, String) -> Unit = { srcCode, dstCode ->
        captionJob?.cancel()
        sourceTranslateLangCode = srcCode
        targetTranslateLangCode = dstCode
        isAiCaptionsEnabled = true
        UniversalPlayerFactory.disableTrackType(exoPlayer, C.TRACK_TYPE_TEXT, true)
        val anchorMs = runCatching { exoPlayer.currentPosition }.getOrDefault(0L)
        val totalDur = runCatching { exoPlayer.duration }.getOrDefault(durationMs).coerceAtLeast(durationMs)
        val existingSource = if (loadedExternalCues.isNotEmpty()) loadedExternalCues else aiCaptionCues
        captionJob = scope.launch {
            val translated = SyncedSubtitleTranslator.translateVideoOrLoadedSubtitles(
                context = context,
                videoUri = resolvedStreamUri,
                mediaKey = mediaCaptionKey,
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
                showStatusToast("Translated to $targetName")
            }
        }
    }

    DisposableEffect(audioSessionId) {
        val created = if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != 0) {
            runCatching { LoudnessEnhancer(audioSessionId) }.getOrNull()
        } else null
        loudnessEnhancer = created
        onDispose {
            runCatching {
                created?.enabled = false
                created?.release()
            }
            if (loudnessEnhancer === created) loudnessEnhancer = null
        }
    }

    LaunchedEffect(ui.boostedVolumeFraction, loudnessEnhancer) {
        val gainMb = UniversalPlayerFactory.computeLoudnessGainMb(ui.boostedVolumeFraction)
        runCatching {
            loudnessEnhancer?.apply {
                setTargetGain(gainMb)
                enabled = gainMb > 0
            }
        }
    }

    LaunchedEffect(ui.loopMode) {
        exoPlayer.repeatMode = ui.loopMode.exoRepeatMode
    }

    LaunchedEffect(activeUri, activeFilePath, durationMs, latestTracksSnapshot) {
        val loaded = videoChapterRepository.loadChapters(
            videoUri = activeUri,
            filePath = activeFilePath,
            durationMs = durationMs,
            tracks = latestTracksSnapshot
        )
        if (loaded.isNotEmpty()) {
            videoChapters = loaded
        }
        val siblingUris = effectivePlaylist
            .filter { it.uri != activeUri }
            .take(3)
            .map { it.uri }
        val detectedSkip = com.example.photo.engine.player.SmartSegmentDetector.detectOrLoadSegments(
            context = context,
            dao = repository.videoSkipSegmentDao,
            videoUri = activeUri,
            durationMs = durationMs,
            chapters = loaded,
            siblingEpisodeUris = siblingUris
        )
        skipSegments = detectedSkip
    }
    LaunchedEffect(aiCaptionCues, loadedExternalCues, videoChapters, durationMs) {
        val baseCues = aiCaptionCues.ifEmpty { loadedExternalCues }
        if (baseCues.isNotEmpty() || videoChapters.isNotEmpty()) {
            val sponsorSegments = com.example.photo.engine.player.SponsorSegmentDetector.detectSponsorSegments(
                cues = baseCues,
                chapters = videoChapters,
                durationMs = durationMs
            )
            if (sponsorSegments.isNotEmpty()) {
                val nonSponsors = skipSegments.filterNot { it.type == com.example.photo.engine.player.SkipSegmentType.SPONSOR }
                skipSegments = (nonSponsors + sponsorSegments).sortedBy { it.startMs }
            }
        }
    }
    LaunchedEffect(dualSubtitlesEnabled, secondarySubtitleLangCode, aiCaptionCues, loadedExternalCues) {
        if (!dualSubtitlesEnabled) {
            secondarySubtitleCues = emptyList()
            return@LaunchedEffect
        }
        val baseCues = aiCaptionCues.ifEmpty { loadedExternalCues }
        if (baseCues.isEmpty()) return@LaunchedEffect
        val srcLang = if (sourceTranslateLangCode == "auto") {
            SubtitleCueUtils.detectSourceLanguageFromText(baseCues.take(8).joinToString(" ") { it.originalText })
        } else sourceTranslateLangCode
        val translated = com.example.photo.engine.player.SubtitleTranslator.translateCues(
            context = context,
            mediaKey = "${mediaCaptionKey}_dual_$secondarySubtitleLangCode",
            sourceCues = baseCues,
            sourceLanguageCode = srcLang,
            targetLanguageCode = secondarySubtitleLangCode,
            onProgress = {}
        )
        if (translated.isNotEmpty()) {
            secondarySubtitleCues = translated
        }
    }

    val activeSkipSegment = remember(skipSegments, positionMs, dismissedSkipKeys, ui.isScrubbing) {
        if (ui.isScrubbing) null
        else {
            com.example.photo.engine.player.SmartSegmentDetector
                .findActiveSkipSegment(skipSegments, positionMs)
                ?.takeIf { SkipSegmentPolicy.segmentUniqueKey(it) !in dismissedSkipKeys }
        }
    }

    LaunchedEffect(activeSkipSegment, autoSkipIntroOutro, autoSkipSponsors) {
        val seg = activeSkipSegment ?: return@LaunchedEffect
        if (SkipSegmentPolicy.shouldAutoSkip(seg, autoSkipIntroOutro, autoSkippedKeys, autoSkipSponsorsEnabled = autoSkipSponsors)) {
            autoSkippedKeys = autoSkippedKeys + SkipSegmentPolicy.segmentUniqueKey(seg)
            exoPlayer.seekTo(seg.endMs)
            positionMs = seg.endMs
            showStatusToast(seg.type.autoSkipToast)
        }
    }

    val applyVideoQualitySelection: (VideoQualityOption) -> Unit = { option ->
        selectedQuality = option
        val res = VideoQualityController.applyQualityToPlayer(
            player = exoPlayer,
            trackSelector = trackSelector,
            option = option,
            nativeWidth = videoWidth,
            nativeHeight = videoHeight,
            currentTracks = runCatching { exoPlayer.currentTracks }.getOrNull()
        )
        downscaleBlurRadiusPx = res.blurRadiusPx
        val (targetBufW, targetBufH) = RealVideoQualitySurface.applyBufferScaleToSurfaceView(
            videoSurfaceView = ui.playerViewRef?.videoSurfaceView,
            selected = option,
            nativeWidth = videoWidth,
            nativeHeight = videoHeight,
            blurRadiusPx = res.blurRadiusPx,
            isInPip = ui.isInPip
        )
        activeBufferSize = targetBufW to targetBufH

        val subId = cloudOwnerSubId
        val baseUrlStr = activeUri.toString()
        if (!subId.isNullOrBlank() && VideoQualityController.isGooglePhotosVideoCdnUrl(baseUrlStr)) {
            val targetStreamUrl = VideoQualityController.resolveGooglePhotosQualityUrl(baseUrlStr, option)
            if (targetStreamUrl != resolvedStreamUri.toString()) {
                val resumeAt = exoPlayer.currentPosition.coerceAtLeast(0L)
                val wasPlaying = exoPlayer.playWhenReady || exoPlayer.isPlaying
                cloudQualityTagFallbackUsed = false
                resolvedStreamUri = Uri.parse(targetStreamUrl)
                UniversalPlayerFactory.prepareUri(exoPlayer, resolvedStreamUri, activeTitle)
                if (resumeAt > 0L) exoPlayer.seekTo(resumeAt)
                exoPlayer.playWhenReady = wasPlaying
            }
        }

        val toastText = if (option != VideoQualityOption.AUTO && targetBufW > 0 && targetBufH > 0) {
            "Video quality: ${option.pillLabel} (${targetBufW}×${targetBufH})"
        } else {
            "Video quality: ${option.pillLabel}"
        }
        showStatusToast(toastText)
    }

    val cancelFullscreenProxyTranscode: () -> Unit = {
        fullscreenProxyJob?.cancel()
        fullscreenProxyJob = null
        fullscreenProxyProgress = null
        fullscreenProxyTargetLabel = null
    }

    val hotSwapFullscreenPlaybackUri: (Uri) -> Unit = { targetUri ->
        val resumeAt = exoPlayer.currentPosition.coerceAtLeast(0L)
        val wasPlaying = UniversalPlayerFactory.isPlayerActivelyPlaying(exoPlayer)
        val item = UniversalPlayerFactory.buildMediaItemWithSubtitle(
            uri = targetUri,
            title = activeTitle,
            subtitleUri = externalSubtitleUri,
            subtitleName = externalSubtitleName
        )
        if (currentIndex in 0 until exoPlayer.mediaItemCount) {
            exoPlayer.replaceMediaItem(currentIndex, item)
            exoPlayer.seekTo(currentIndex, resumeAt)
        } else {
            exoPlayer.setMediaItem(item, resumeAt)
        }
        exoPlayer.prepare()
        exoPlayer.playWhenReady = wasPlaying
        if (wasPlaying) {
            exoPlayer.play()
        }
    }

    val applyFullscreenWatchQualityChoice: (WatchQualityChoice) -> Unit = { choice ->
        fullscreenProxyError = null
        val isAdaptiveFullscreen = VideoQualityEngine.isMultiRenditionAdaptiveStream(exoPlayer, resolvedStreamUri)
        if (isAdaptiveFullscreen || !cloudOwnerSubId.isNullOrBlank()) {
            selectedWatchQualityChoice = choice
            applyVideoQualitySelection(choice.linkedOption)
        } else if (choice == WatchQualityChoice.AUTO || choice == WatchQualityChoice.ORIGINAL) {
            cancelFullscreenProxyTranscode()
            if (activeFullscreenProxyUri != null) {
                hotSwapFullscreenPlaybackUri(activeUri)
                activeFullscreenProxyUri = null
            }
            selectedWatchQualityChoice = choice
            selectedQuality = VideoQualityOption.AUTO
            downscaleBlurRadiusPx = 0f
            activeBufferSize = 0 to 0
            showStatusToast("Video quality: ${choice.label}")
        } else {
            val targetH = choice.targetHeight
            if (targetH != null) {
                val sourceForTranscode = activeUri
                val sig = VideoQualityEngine.buildMediaSignature(
                    mediaId = currentVideo.id,
                    sourceUri = sourceForTranscode,
                    fileSizeBytes = activeSizeBytes,
                    dateModifiedSec = currentVideo.dateAdded
                )
                cancelFullscreenProxyTranscode()
                fullscreenProxyJob = scope.launch {
                    try {
                        fullscreenProxyTargetLabel = choice.shortLabel
                        fullscreenProxyProgress = 0.02f
                        val res = VideoQualityEngine.getOrCreateSmoothProxy(
                            context = context,
                            sourceUri = sourceForTranscode,
                            mediaSignature = sig,
                            targetHeight = targetH,
                            onProgress = { prog -> fullscreenProxyProgress = prog }
                        )
                        if (activeUri != sourceForTranscode) return@launch
                        res.onSuccess { proxyFile ->
                            val proxyUri = Uri.fromFile(proxyFile)
                            activeFullscreenProxyUri = proxyUri
                            hotSwapFullscreenPlaybackUri(proxyUri)
                            selectedWatchQualityChoice = choice
                            selectedQuality = choice.linkedOption
                            downscaleBlurRadiusPx = 0f
                            activeBufferSize = 0 to 0
                            showStatusToast("Playing smooth ${choice.shortLabel} copy")
                        }.onFailure { err ->
                            if (err !is CancellationException) {
                                fullscreenProxyError = "Could not build smooth ${choice.shortLabel} copy"
                            }
                        }
                    } finally {
                        fullscreenProxyProgress = null
                        fullscreenProxyTargetLabel = null
                    }
                }
            }
        }
    }

    LaunchedEffect(currentIndex) {
        cancelFullscreenProxyTranscode()
        selectedWatchQualityChoice = WatchQualityChoice.AUTO
        activeFullscreenProxyUri = null
        fullscreenProxyError = null
        VideoQualityController.applyQualityToPlayer(
            player = exoPlayer,
            trackSelector = trackSelector,
            option = VideoQualityOption.AUTO,
            nativeWidth = videoWidth,
            nativeHeight = videoHeight,
            currentTracks = null
        )
        downscaleBlurRadiusPx = 0f
        activeBufferSize = 0 to 0
    }

    LaunchedEffect(ui.playerViewRef, ui.subtitleTextSize) {
        ui.playerViewRef?.subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, ui.subtitleTextSize.spValue)
    }

    LaunchedEffect(ui.statusToastText, ui.statusToastToken) {
        if (ui.statusToastText != null) {
            delay(1500L)
            ui.statusToastText = null
        }
    }

    val techSpec = remember(activeTitle, videoWidth, videoHeight, sampleMimeType, codecsString) {
        UniversalPlayerFactory.extractTechnicalSpec(
            filename = activeTitle,
            width = videoWidth,
            height = videoHeight,
            sampleMimeType = sampleMimeType,
            codecs = codecsString
        )
    }

    val skipBy: (Long) -> Unit = { deltaMs ->
        val effectiveDuration = maxOf(durationMs, exoPlayer.duration.coerceAtLeast(0L))
        val target = UniversalPlayerFactory.computeSkipTargetMs(
            currentPositionMs = exoPlayer.currentPosition,
            deltaMs = deltaMs,
            durationMs = effectiveDuration
        )
        exoPlayer.seekTo(target)
        positionMs = target
        val isForward = deltaMs >= 0L
        val stepSec = (kotlin.math.abs(deltaMs) / 1000L).toInt().coerceAtLeast(1)
        val isActiveSeekBanner = ui.seekIndicatorText?.let { it.startsWith("+") || it.startsWith("-") } == true
        val stackedSec = if (isActiveSeekBanner && ui.seekIndicatorIsForward == isForward) {
            ui.seekIndicatorCumulativeSec + stepSec
        } else {
            stepSec
        }
        ui.seekIndicatorIsForward = isForward
        ui.seekIndicatorCumulativeSec = stackedSec
        ui.seekIndicatorText = if (isForward) "+${stackedSec}s" else "-${stackedSec}s"
        ui.seekIndicatorToken += 1
    }

    val togglePlayPause: () -> Boolean = {
        ui.markPlayerInteraction()
        val nextPlaying = UniversalPlayerFactory.togglePlayPauseDirect(exoPlayer)
        isPlaying = nextPlaying
        if (nextPlaying) {
            ui.isIdlePauseOverlayVisible = false
        }
        ui.controlsVisible = true
        ui.controlsResetToken += 1
        nextPlaying
    }

    val latestActiveUri by rememberUpdatedState(activeUri.toString())
    val latestCurrentIndex by rememberUpdatedState(currentIndex)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestResumeCheckedIndex by rememberUpdatedState(resumeCheckedIndex)
    val latestHasAdvanced by rememberUpdatedState(hasAdvancedPlayback)
    val latestClearedByStartOver by rememberUpdatedState(clearedByStartOver)

    val persistProgressSnapshot: (String, Long, Long, Int) -> Unit = { uri, posMs, durMs, idx ->
        val effectiveDur = durMs.coerceAtLeast(0L)
        val curPos = posMs.coerceAtLeast(0L)
        val allowSave = !isPrivateVaultPlayback &&
            uri.isNotBlank() &&
            effectiveDur > 0L &&
            latestResumeCheckedIndex == idx &&
            (!latestClearedByStartOver || curPos > VideoProgressEntity.MIN_RESUME_POSITION_MS) &&
            (latestHasAdvanced || curPos > VideoProgressEntity.MIN_RESUME_POSITION_MS || VideoProgressEntity.isCompleted(curPos, effectiveDur))
        if (allowSave) {
            resolvedProgressDao.saveProgressAsync(uri, curPos, effectiveDur)
        }
    }

    val playSeriesEpisode: (SeriesEpisodeItem) -> Unit = { episode ->
        val effectiveDur = maxOf(durationMs, exoPlayer.duration.coerceAtLeast(0L))
        persistProgressSnapshot(activeUri.toString(), exoPlayer.currentPosition, effectiveDur, currentIndex)
        val targetUriStr = episode.video.uri.toString()
        val existingIdx = dynamicPlaylist.indexOfFirst { it.uri.toString() == targetUriStr }
        val targetIdx = if (existingIdx >= 0) {
            existingIdx
        } else {
            val idx = dynamicPlaylist.size
            dynamicPlaylist.add(episode.video)
            exoPlayer.addMediaItem(
                MediaItem.Builder()
                    .setUri(episode.video.uri)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(episode.video.filename).build())
                    .build()
            )
            idx
        }
        exoPlayer.seekTo(targetIdx, 0L)
        exoPlayer.playWhenReady = true
        currentIndex = targetIdx
        positionMs = 0L
        isEnded = false
        showStatusToast("S${episode.seasonNumber} E${episode.episodeNumber} • ${episode.episodeTitle}")
    }

    val playPrevious: () -> Unit = {
        val effectiveDur = maxOf(durationMs, exoPlayer.duration.coerceAtLeast(0L))
        if (UniversalPlayerFactory.shouldRestartOnPrevious(exoPlayer.currentPosition, hasPreviousVideo)) {
            exoPlayer.seekTo(0L)
            positionMs = 0L
        } else if (prevSeriesEpisode != null) {
            playSeriesEpisode(prevSeriesEpisode)
        } else if (exoPlayer.hasPreviousMediaItem()) {
            persistProgressSnapshot(activeUri.toString(), exoPlayer.currentPosition, effectiveDur, currentIndex)
            exoPlayer.seekToPreviousMediaItem()
        }
    }

    val playNext: () -> Unit = {
        if (nextSeriesEpisode != null) {
            playSeriesEpisode(nextSeriesEpisode)
        } else if (exoPlayer.hasNextMediaItem()) {
            val effectiveDur = maxOf(durationMs, exoPlayer.duration.coerceAtLeast(0L))
            persistProgressSnapshot(activeUri.toString(), exoPlayer.currentPosition, effectiveDur, currentIndex)
            exoPlayer.seekToNextMediaItem()
        }
    }

    var isExplicitUserExit by remember { mutableStateOf(false) }
    val exitPlayer: () -> Unit = {
        isExplicitUserExit = true
        val effectiveDur = maxOf(durationMs, exoPlayer.duration.coerceAtLeast(0L))
        persistProgressSnapshot(activeUri.toString(), exoPlayer.currentPosition, effectiveDur, currentIndex)
        GlimpsePlaybackService.stopService(context)
        activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onBackClick()
    }

    val safeViewKeyguardLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            ui.isSafeViewLocked = false
            ui.showSafeViewBackPrompt = false
            com.example.photo.ui.screens.viewer.SafeViewLockController.stopLockTaskSafe(activity)
            if (!ui.isOrientationLocked) {
                sensorAutoRotateController.resetLastDispatched()
            }
            ui.controlsVisible = true
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            showStatusToast("Safe-View unlocked")
        } else {
            ui.safeViewRevealToken += 1
        }
    }

    LaunchedEffect(ui.showSafeViewBackPrompt) {
        if (ui.showSafeViewBackPrompt) {
            delay(1_800L)
            ui.showSafeViewBackPrompt = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            fullscreenProxyJob?.cancel()
            com.example.photo.ui.screens.viewer.SafeViewLockController.stopLockTaskSafe(activity)
        }
    }

    BackHandler {
        if (ui.isSafeViewLocked) {
            ui.safeViewRevealToken += 1
            ui.showSafeViewBackPrompt = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            return@BackHandler
        }
        when {
            ui.showRenameVideoDialog -> ui.showRenameVideoDialog = false
            ui.showMoreVideosOverlay -> ui.showMoreVideosOverlay = false
            ui.activeSheet != PlayerOverlaySheet.NONE -> ui.activeSheet = PlayerOverlaySheet.NONE
            else -> exitPlayer()
        }
    }

    // Observe Picture-in-Picture transitions reactively via CompositionLocal + Activity listener
    LaunchedEffect(hostIsInPip) {
        ui.isInPip = hostIsInPip
    }
    DisposableEffect(componentActivity) {
        var wasInPip = componentActivity?.let {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && it.isInPictureInPictureMode
        } ?: false
        val listener = Consumer<PictureInPictureModeChangedInfo> { info ->
            val nowInPip = info.isInPictureInPictureMode
            ui.isInPip = nowInPip
            val act = componentActivity
            if (act != null && PipController.shouldPauseOnPipExit(
                    wasInPip = wasInPip,
                    nowInPip = nowInPip,
                    isLifecycleStoppedOrCreated = !act.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED),
                    isMusicModeActive = ui.isAudioOnlyMode,
                    isChangingConfigurations = act.isChangingConfigurations
                )
            ) {
                exoPlayer.pause()
            }
            wasInPip = nowInPip
        }
        componentActivity?.addOnPictureInPictureModeChangedListener(listener)
        onDispose {
            componentActivity?.removeOnPictureInPictureModeChangedListener(listener)
        }
    }

    LaunchedEffect(audioSessionId, ui.nightModeEnabled, ui.voiceBoostEnabled) {
        smartAudioEnhancer.applyState(
            audioSessionId = audioSessionId,
            state = SmartAudioEnhancerState(
                nightModeEnabled = ui.nightModeEnabled,
                voiceBoostEnabled = ui.voiceBoostEnabled
            )
        )
    }
    DisposableEffect(smartAudioEnhancer) {
        onDispose { smartAudioEnhancer.release() }
    }
    DisposableEffect(context, exoPlayer) {
        val noisyReceiver = PlayerLifecycleManager.registerNoisyAudioReceiver(context) {
            if (exoPlayer.isPlaying) {
                exoPlayer.pause()
            }
        }
        onDispose {
            runCatching { context.unregisterReceiver(noisyReceiver) }
        }
    }
    LaunchedEffect(ui.sharpFrameToast) {
        if (ui.sharpFrameToast != null) {
            delay(4_500L)
            ui.sharpFrameToast = null
        }
    }
    LaunchedEffect(activeUri, currentVideo.id) {
        videoBookmarks = withContext(Dispatchers.IO) {
            bookmarkDao.getBookmarksForVideo(activeUri.toString(), currentVideo.id)
        }
    }
    LaunchedEffect(ui.skipSilencesEnabled, activeUri, durationMs) {
        if (!ui.skipSilencesEnabled) {
            silentIntervals = emptyList()
            isCurrentlySkippingSilence = false
            return@LaunchedEffect
        }
        val dur = maxOf(durationMs, exoPlayer.duration.coerceAtLeast(0L))
        if (dur > 0L) {
            val anchorNow = exoPlayer.currentPosition.coerceAtLeast(0L)
            silentIntervals = withContext(Dispatchers.IO) {
                SilenceSkipProcessor.detectSilentAndStaticIntervals(
                    context = context,
                    videoUri = activeUri,
                    filePath = activeFilePath,
                    anchorPositionMs = anchorNow,
                    durationMs = dur
                )
            }
        }
    }
    LaunchedEffect(selectedLutPreset, exoPlayer) {
        runCatching {
            exoPlayer.setVideoEffects(VideoLutEffectsEngine.buildLiveVideoEffects(selectedLutPreset))
        }
    }

    // Handle PiP RemoteAction intents (Previous, Play/Pause, Next)
    DisposableEffect(exoPlayer) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val cmd = PipController.resolvePipCommandFromIntent(intent)
                if (cmd == 0) return
                when (cmd) {
                    UniversalPlayerFactory.PIP_CMD_PREVIOUS -> playPrevious()
                    UniversalPlayerFactory.PIP_CMD_PLAY_PAUSE -> {
                        val nextPlaying = UniversalPlayerFactory.togglePlayPauseDirect(exoPlayer)
                        isPlaying = nextPlaying
                        if (activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val allowAutoPip = PipController.shouldEnableAutoPip(
                                isPlaying = nextPlaying,
                                isMusicModeActive = ui.isAudioOnlyMode,
                                isLocked = ui.isLocked
                            )
                            (activity as? com.example.photo.MainActivity)?.updateAutoPipConfig(
                                autoEnter = allowAutoPip,
                                paramsProvider = {
                                    PipController.buildPipParams(
                                        context = context,
                                        videoWidth = videoWidth,
                                        videoHeight = videoHeight,
                                        isPlaying = nextPlaying,
                                        sourceRectHint = ui.videoSurfaceBounds,
                                        autoEnterEnabled = allowAutoPip
                                    )
                                },
                                forceActionUpdate = true
                            )
                        }
                    }
                    UniversalPlayerFactory.PIP_CMD_NEXT -> playNext()
                    PlayerLifecycleManager.PIP_CMD_SKIP_BACK_10S -> {
                        val target = PlayerLifecycleManager.computeSkipPositionMs(
                            exoPlayer.currentPosition,
                            -PlayerLifecycleManager.PIP_SKIP_INTERVAL_MS,
                            exoPlayer.duration.coerceAtLeast(durationMs)
                        )
                        exoPlayer.seekTo(target)
                        positionMs = target
                    }
                    PlayerLifecycleManager.PIP_CMD_SKIP_FORWARD_10S -> {
                        val target = PlayerLifecycleManager.computeSkipPositionMs(
                            exoPlayer.currentPosition,
                            PlayerLifecycleManager.PIP_SKIP_INTERVAL_MS,
                            exoPlayer.duration.coerceAtLeast(durationMs)
                        )
                        exoPlayer.seekTo(target)
                        positionMs = target
                    }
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
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    LaunchedEffect(ui.playerContainerWindowRect, videoWidth, videoHeight, ui.isInPip) {
        if (!ui.isInPip) {
            val rect = ui.playerContainerWindowRect
            if (rect != null && !rect.isEmpty) {
                ui.videoSurfaceBounds = PipController.computeFittedVideoSourceRectHint(
                    containerLeft = rect.left,
                    containerTop = rect.top,
                    containerRight = rect.right,
                    containerBottom = rect.bottom,
                    videoWidth = videoWidth,
                    videoHeight = videoHeight
                )
            }
        }
    }

    // Keep MainActivity auto-PiP provider synced & update PiP RemoteAction icons, preset aspectRatio & sourceRectHint live
    LaunchedEffect(isPlaying, ui.isLocked, ui.isAudioOnlyMode, videoWidth, videoHeight, ui.isInPip, ui.videoSurfaceBounds) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val allowAutoEnter = !ui.isLocked && !ui.isAudioOnlyMode && isPlaying
            val provider: () -> PictureInPictureParams = {
                PipController.buildPipParams(
                    context = context,
                    videoWidth = videoWidth,
                    videoHeight = videoHeight,
                    isPlaying = isPlaying,
                    sourceRectHint = ui.videoSurfaceBounds,
                    autoEnterEnabled = allowAutoEnter
                )
            }
            onPipHostStateChanged(allowAutoEnter, provider)
        } else {
            onPipHostStateChanged(false, null)
        }
    }

    DisposableEffect(activity) {
        onDispose {
            onPipHostStateChanged(false, null)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && activity != null) {
                runCatching {
                    activity.setPictureInPictureParams(
                        PictureInPictureParams.Builder()
                            .setAutoEnterEnabled(false)
                            .build()
                    )
                }
            }
        }
    }

    val forceRefreshAndPrepareCloudVideo: (Long) -> Unit = { resumePosMs ->
        val subId = cloudOwnerSubId
        playbackError = null
        isBuffering = true
        if (subId.isNullOrBlank()) {
            UniversalPlayerFactory.prepareUri(exoPlayer, resolvedStreamUri, activeTitle)
            if (resumePosMs > 0L) exoPlayer.seekTo(resumePosMs)
        } else {
            scope.launch {
                val resolved = withContext(Dispatchers.IO) {
                    cloudDataSourceFactory?.requestForceRefresh()
                    CloudMediaAuthRegistry.clearAndRefreshToken(subId)
                    CloudMediaAuthRegistry.resolveCloudVideoStream(
                        cloudMediaId = cloudMediaId,
                        ownerSubId = subId,
                        currentUri = resolvedStreamUri,
                        forceRefresh = true
                    )
                }
                resolvedStreamUri = resolved.uri
                val updatedItem = MediaItem.Builder()
                    .setUri(resolved.uri)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(activeTitle).build())
                    .build()
                if (currentIndex in 0 until exoPlayer.mediaItemCount) {
                    exoPlayer.replaceMediaItem(currentIndex, updatedItem)
                    exoPlayer.seekTo(currentIndex, resumePosMs.coerceAtLeast(0L))
                } else {
                    exoPlayer.setMediaItem(updatedItem, resumePosMs.coerceAtLeast(0L))
                }
                exoPlayer.prepare()
                exoPlayer.playWhenReady = true
            }
        }
    }

    // Bind Player.Listener cleanly
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val prevIdx = latestCurrentIndex
                val idx = exoPlayer.currentMediaItemIndex
                if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && prevIdx in dynamicPlaylist.indices && prevIdx != idx) {
                    val finishedItem = dynamicPlaylist[prevIdx]
                    val finishedDur = maxOf(latestDurationMs, finishedItem.durationMs)
                    if (!isPrivateVaultPlayback && finishedDur > 0L) {
                        resolvedProgressDao.saveProgressAsync(finishedItem.uri.toString(), finishedDur, finishedDur)
                    }
                }
                if (idx in dynamicPlaylist.indices) {
                    currentIndex = idx
                    positionMs = 0L
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = UniversalPlayerFactory.isPlayerActivelyPlaying(exoPlayer)
                if (playing) {
                    ui.isIdlePauseOverlayVisible = false
                    if (pausedAtWallClockMs > 0L) {
                        val pausedDurationMs = System.currentTimeMillis() - pausedAtWallClockMs
                        pausedAtWallClockMs = 0L
                        val rewindTargetMs = com.example.photo.engine.player.VideoSmartPlaybackAssist
                            .computeResumeRewindTargetMs(
                                currentPositionMs = exoPlayer.currentPosition,
                                pausedDurationMs = pausedDurationMs
                            )
                        if (rewindTargetMs != null) {
                            exoPlayer.seekTo(rewindTargetMs)
                            positionMs = rewindTargetMs
                            showAutoRewindToast = true
                        }
                    }
                    if (exoPlayer.currentPosition > 0L) hasAdvancedPlayback = true
                    if (!ui.isAudioOnlyMode) {
                        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                } else {
                    if (pausedAtWallClockMs == 0L) {
                        pausedAtWallClockMs = System.currentTimeMillis()
                    }
                    activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    val idx = exoPlayer.currentMediaItemIndex
                    val item = dynamicPlaylist.getOrNull(idx)
                    val effectiveDur = maxOf(latestDurationMs, exoPlayer.duration.coerceAtLeast(0L), item?.durationMs ?: 0L)
                    persistProgressSnapshot(
                        item?.uri?.toString() ?: latestActiveUri,
                        exoPlayer.currentPosition,
                        effectiveDur,
                        idx
                    )
                }
            }

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                isPlaying = UniversalPlayerFactory.isPlayerActivelyPlaying(exoPlayer)
                if (playWhenReady) {
                    ui.isIdlePauseOverlayVisible = false
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                isEnded = playbackState == Player.STATE_ENDED
                if (exoPlayer.duration > 0 && exoPlayer.duration != C.TIME_UNSET) {
                    durationMs = exoPlayer.duration
                }
                if (playbackState == Player.STATE_ENDED) {
                    val idx = exoPlayer.currentMediaItemIndex
                    val item = dynamicPlaylist.getOrNull(idx)
                    val effectiveDur = maxOf(latestDurationMs, exoPlayer.duration.coerceAtLeast(0L), item?.durationMs ?: 0L)
                    if (!isPrivateVaultPlayback && effectiveDur > 0L) {
                        resolvedProgressDao.saveProgressAsync(
                            item?.uri?.toString() ?: latestActiveUri,
                            effectiveDur,
                            effectiveDur
                        )
                    }
                }
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                val (orientedW, orientedH) = PipController.resolveOrientedVideoDimensions(
                    rawWidth = size.width,
                    rawHeight = size.height,
                    unappliedRotationDegrees = size.unappliedRotationDegrees,
                    pixelWidthHeightRatio = size.pixelWidthHeightRatio
                )
                if (orientedW > 0 && orientedH > 0) {
                    videoWidth = orientedW
                    videoHeight = orientedH
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                for (group in tracks.groups) {
                    if (group.type == C.TRACK_TYPE_VIDEO && group.length > 0) {
                        val fmt = group.getTrackFormat(0)
                        if (fmt.sampleMimeType != null) sampleMimeType = fmt.sampleMimeType
                        if (fmt.codecs != null) codecsString = fmt.codecs
                        if (fmt.frameRate > 0f) videoFrameRate = fmt.frameRate
                        if (fmt.width > 0 && fmt.height > 0 && (videoWidth <= 0 || videoHeight <= 0)) {
                            val (orientedW, orientedH) = PipController.resolveOrientedVideoDimensions(
                                rawWidth = fmt.width,
                                rawHeight = fmt.height,
                                unappliedRotationDegrees = fmt.rotationDegrees,
                                pixelWidthHeightRatio = fmt.pixelWidthHeightRatio
                            )
                            if (orientedW > 0 && orientedH > 0) {
                                videoWidth = orientedW
                                videoHeight = orientedH
                            }
                        }
                    }
                }
                availableTrackShortEdges = VideoQualityController.extractVideoTrackShortEdges(tracks)
                ui.audioTracks = UniversalPlayerFactory.extractTracksByType(tracks, C.TRACK_TYPE_AUDIO)
                ui.subtitleTracks = UniversalPlayerFactory.extractTracksByType(tracks, C.TRACK_TYPE_TEXT)
                latestTracksSnapshot = tracks
            }

            override fun onPlayerError(error: PlaybackException) {
                if (UniversalPlayerFactory.tryDisableSubtitlesAndRetry("VideoPlayerScreen", exoPlayer, error, activeUri.toString())) {
                    playbackError = null
                    isBuffering = true
                    ui.showStatusToast("Subtitles disabled to keep video playing")
                    return
                }
                val subId = cloudOwnerSubId
                if (!subId.isNullOrBlank() &&
                    !cloudQualityTagFallbackUsed &&
                    resolvedStreamUri.toString() != activeUri.toString()
                ) {
                    cloudQualityTagFallbackUsed = true
                    val resumeAt = exoPlayer.currentPosition.coerceAtLeast(0L)
                    resolvedStreamUri = activeUri
                    UniversalPlayerFactory.prepareUri(exoPlayer, activeUri, activeTitle)
                    if (resumeAt > 0L) exoPlayer.seekTo(resumeAt)
                    return
                }
                if (!subId.isNullOrBlank() &&
                    !cloudRecoveryAttempted &&
                    CloudVideoDataSourceFactory.isRecoverableCloudPlaybackError(error)
                ) {
                    cloudRecoveryAttempted = true
                    val resumeAt = exoPlayer.currentPosition.coerceAtLeast(0L)
                    forceRefreshAndPrepareCloudVideo(resumeAt)
                    return
                }
                if (UniversalPlayerFactory.shouldTriggerAutoSoftwareDecoderFallback(
                        currentMode = ui.decoderMode,
                        alreadyAttemptedForItem = autoSwFallbackAttempted
                    )
                ) {
                    autoSwFallbackAttempted = true
                    playbackError = null
                    isBuffering = true
                    ui.pendingDecoderRestorePosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                    ui.pendingDecoderRestorePlaying = true
                    ui.decoderMode = VideoDecoderMode.SOFTWARE
                    ui.showStatusToast("Switched to Software Decoder for smoother playback")
                    return
                }
                playbackError = error.localizedMessage ?: "Unsupported video stream"
                isBuffering = false
                isPlaying = false
            }

            override fun onAudioSessionIdChanged(newSessionId: Int) {
                audioSessionId = newSessionId
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            val idx = exoPlayer.currentMediaItemIndex
            val item = dynamicPlaylist.getOrNull(idx)
            val effectiveDur = maxOf(latestDurationMs, exoPlayer.duration.coerceAtLeast(0L), item?.durationMs ?: 0L)
            persistProgressSnapshot(
                item?.uri?.toString() ?: latestActiveUri,
                exoPlayer.currentPosition,
                effectiveDur,
                idx
            )
            onPipHostStateChanged(false, null)
            exoPlayer.removeListener(listener)
            val keepAudioAlive = ui.isAudioOnlyMode && !isExplicitUserExit && (exoPlayer.isPlaying || exoPlayer.playWhenReady)
            if (keepAudioAlive) {
                GlimpsePlaybackService.transferPlayerOwnershipToService()
            } else {
                GlimpsePlaybackService.stopService(context)
            }
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            UniversalPlayerFactory.clearWindowBrightnessOverride(activity)
            if (!keepAudioAlive) {
                exoPlayer.release()
            }
        }
    }

    // Lifecycle ON_STOP save + pause unless in Picture-in-Picture OR Audio-Only background playback
    DisposableEffect(lifecycleOwner, exoPlayer, ui.isAudioOnlyMode) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                val idx = exoPlayer.currentMediaItemIndex
                val item = dynamicPlaylist.getOrNull(idx)
                val effectiveDur = maxOf(latestDurationMs, exoPlayer.duration.coerceAtLeast(0L), item?.durationMs ?: 0L)
                persistProgressSnapshot(
                    item?.uri?.toString() ?: latestActiveUri,
                    exoPlayer.currentPosition,
                    effectiveDur,
                    idx
                )
                val inPipNow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                    activity?.isInPictureInPictureMode == true
                val keepServiceAlive = GlimpsePlaybackService.isMusicModeSessionActive &&
                    (exoPlayer.isPlaying || exoPlayer.playWhenReady)
                if (!inPipNow && !ui.isAudioOnlyMode && !keepServiceAlive) exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Auto-resume from saved checkpoint on open or playlist track switch
    LaunchedEffect(exoPlayer, currentIndex, activeUri) {
        val idxSnapshot = currentIndex
        val uriKey = activeUri.toString()
        if (idxSnapshot !in autoResumedIndices) {
            val saved = resolvedProgressDao.getCachedProgress(uriKey) ?: resolvedProgressDao.getProgress(uriKey)
            if (currentIndex != idxSnapshot) return@LaunchedEffect
            if (VideoProgressEntity.shouldAutoResume(saved)) {
                val resumeAt = saved!!.lastPositionMs
                exoPlayer.seekTo(resumeAt)
                positionMs = resumeAt
                hasAdvancedPlayback = true
                clearedByStartOver = false
                resumedFromToastMs = resumeAt
                resumedToastToken += 1
            }
            autoResumedIndices = autoResumedIndices + idxSnapshot
        }
        resumeCheckedIndex = idxSnapshot
    }

    // Auto-play next video countdown (3s) & End-of-video Sleep Timer handling
    LaunchedEffect(isEnded, autoplayEnabled, hasNextVideo, ui.loopMode, ui.sleepTimerMode, currentIndex) {
        if (isEnded && ui.sleepTimerMode == SleepTimerMode.END_OF_VIDEO) {
            ui.autoplayCountdownSec = null
            for (step in 1..20) {
                exoPlayer.volume = (1f - step / 20f).coerceIn(0f, 1f)
                delay(100L)
            }
            exoPlayer.pause()
            exoPlayer.volume = 1f
            ui.sleepTimerMode = SleepTimerMode.OFF
            ui.sleepRemainingSeconds = 0
            showStatusToast("Sleep timer paused playback")
        } else if (isEnded && autoplayEnabled && hasNextVideo && ui.loopMode != VideoLoopMode.ONE) {
            for (sec in 3 downTo 1) {
                ui.autoplayCountdownSec = sec
                delay(1000L)
            }
            ui.autoplayCountdownSec = null
            playNext()
        } else {
            ui.autoplayCountdownSec = null
        }
    }

    // Sleep Timer live countdown & smooth 2-second audio fade-out
    LaunchedEffect(ui.sleepTimerMode, ui.sleepTimerToken) {
        if (ui.sleepTimerMode == SleepTimerMode.MINUTES) {
            while (ui.sleepRemainingSeconds > 0 && ui.sleepTimerMode == SleepTimerMode.MINUTES) {
                delay(1000L)
                ui.sleepRemainingSeconds = (ui.sleepRemainingSeconds - 1).coerceAtLeast(0)
            }
            if (ui.sleepTimerMode == SleepTimerMode.MINUTES && ui.sleepRemainingSeconds == 0) {
                for (step in 1..20) {
                    exoPlayer.volume = (1f - step / 20f).coerceIn(0f, 1f)
                    delay(100L)
                }
                exoPlayer.pause()
                exoPlayer.volume = 1f
                ui.sleepTimerMode = SleepTimerMode.OFF
                showStatusToast("Sleep timer paused playback")
            }
        }
    }

    // Collapse all HUD chrome immediately and checkpoint progress when entering Picture-in-Picture
    LaunchedEffect(ui.isInPip) {
        if (ui.isInPip) {
            ui.controlsVisible = false
            ui.isPlayerHudVisible = false
            ui.activeSheet = PlayerOverlaySheet.NONE
            ui.showMoreVideosOverlay = false
            ui.showAddBookmarkDialog = false
            ui.showRenameVideoDialog = false
            ui.showUnlockPill = false
            ui.showManualRotatePrompt = false
            val effectiveDur = maxOf(durationMs, exoPlayer.duration.coerceAtLeast(0L))
            persistProgressSnapshot(activeUri.toString(), exoPlayer.currentPosition, effectiveDur, currentIndex)
        }
    }

    // Periodic 5-second progress checkpoint on Dispatchers.IO while playing
    LaunchedEffect(exoPlayer, currentIndex, isPlaying, activeUri) {
        if (!isPlaying) return@LaunchedEffect
        while (true) {
            delay(5_000L)
            val curPos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val effectiveDur = maxOf(durationMs, exoPlayer.duration.coerceAtLeast(0L))
            if (curPos > 0L) hasAdvancedPlayback = true
            if (curPos > VideoProgressEntity.MIN_RESUME_POSITION_MS) clearedByStartOver = false
            persistProgressSnapshot(activeUri.toString(), curPos, effectiveDur, currentIndex)
        }
    }

    // Auto-dismiss Resumed From pill after 4.5s
    LaunchedEffect(resumedToastToken) {
        if (resumedToastToken > 0) {
            delay(4500L)
            resumedFromToastMs = null
        }
    }

    // Smooth 200ms timeline ticker (runs only while actively playing to avoid paused recomposition churn)
    LaunchedEffect(exoPlayer, isPlaying, ui.isScrubbing, abLoopRange, loopingChapterIndex) {
        if (!ui.isScrubbing) {
            val initialPos = exoPlayer.currentPosition.coerceAtLeast(0L)
            positionMs = initialPos
            if (exoPlayer.duration > 0 && exoPlayer.duration != C.TIME_UNSET) {
                durationMs = exoPlayer.duration
            }
        }
        if (!isPlaying && !abLoopRange.isActive && loopingChapterIndex == null) {
            if (isCurrentlySkippingSilence) isCurrentlySkippingSilence = false
            return@LaunchedEffect
        }
        while (true) {
            if (!ui.isScrubbing) {
                val cur = exoPlayer.currentPosition.coerceAtLeast(0L)
                val loopIdx = loopingChapterIndex
                val loopChapter = if (loopIdx != null) videoChapters.getOrNull(loopIdx) else null
                if (LoopAndBookmarksController.shouldLoopBackToA(cur, abLoopRange)) {
                    val startA = abLoopRange.pointAMs ?: 0L
                    exoPlayer.seekTo(startA)
                    positionMs = startA
                } else if (loopChapter != null && cur >= loopChapter.endMs - 150L) {
                    exoPlayer.seekTo(loopChapter.startMs)
                    positionMs = loopChapter.startMs
                } else {
                    positionMs = cur
                }
                if (isPlaying && !ui.isLongPressBoosted) {
                    val silenceDecision = SilenceSkipProcessor.evaluatePlaybackSpeed(
                        positionMs = positionMs,
                        normalSpeed = ui.playbackSpeed,
                        intervals = silentIntervals,
                        enabled = ui.skipSilencesEnabled
                    )
                    if (isCurrentlySkippingSilence != silenceDecision.isSkippingSilence) {
                        isCurrentlySkippingSilence = silenceDecision.isSkippingSilence
                        exoPlayer.setPlaybackSpeed(silenceDecision.targetSpeed)
                    }
                } else if (isCurrentlySkippingSilence) {
                    isCurrentlySkippingSilence = false
                }
                if (cur > 0L) hasAdvancedPlayback = true
                if (cur > VideoProgressEntity.MIN_RESUME_POSITION_MS) clearedByStartOver = false
                if (exoPlayer.duration > 0 && exoPlayer.duration != C.TIME_UNSET) {
                    durationMs = exoPlayer.duration
                }
            }
            delay(200L)
        }
    }

    // Auto-hide controls after 12.0s (resets on any HUD/dial/gesture interaction; stays visible in Audio Mode)
    LaunchedEffect(
        ui.controlsVisible,
        ui.controlsResetToken,
        ui.lastInteractionTimestampMs,
        isPlaying,
        ui.isScrubbing,
        ui.activeSheet,
        ui.isLongPressBoosted,
        ui.isLocked,
        ui.isAudioOnlyMode
    ) {
        if (ui.controlsVisible && isPlaying && !ui.isScrubbing && ui.activeSheet == PlayerOverlaySheet.NONE && !ui.isLongPressBoosted && !ui.isLocked && !ui.isAudioOnlyMode) {
            delay(UniversalPlayerFactory.FULLSCREEN_HUD_AUTO_HIDE_MS)
            ui.controlsVisible = false
        }
    }

    // Show left dark shadow + video metadata overlay on playback start for 10s, then fade out (500ms)
    LaunchedEffect(activeUri, currentIndex) {
        ui.isIntroMetadataVisible = true
        delay(CinematicIdlePausePolicy.INTRO_METADATA_DURATION_MS)
        ui.isIntroMetadataVisible = false
    }

    // 2.0s Ambient Cinematic Idle Pause Timer (fades out HUD into left-vignette metadata card when paused cleanly)
    LaunchedEffect(
        isPlaying,
        ui.lastInteractionTimestampMs,
        ui.isScrubbing,
        ui.activeSheet,
        ui.isLocked,
        ui.isInPip,
        ui.isAudioOnlyMode,
        ui.showMoreVideosOverlay
    ) {
        if (isPlaying ||
            ui.isScrubbing ||
            ui.activeSheet != PlayerOverlaySheet.NONE ||
            ui.isLocked ||
            ui.isInPip ||
            ui.isAudioOnlyMode ||
            ui.showMoreVideosOverlay
        ) {
            ui.isIdlePauseOverlayVisible = false
            return@LaunchedEffect
        }
        ui.isIdlePauseOverlayVisible = false
        delay(CinematicIdlePausePolicy.IDLE_PAUSE_DELAY_MS)
        if (CinematicIdlePausePolicy.shouldDisplayOverlay(
                isPlaying = isPlaying,
                isIdleTimerElapsed = true,
                isScrubbing = ui.isScrubbing,
                hasActiveSheet = ui.activeSheet != PlayerOverlaySheet.NONE,
                isLocked = ui.isLocked,
                isInPip = ui.isInPip,
                isAudioOnlyMode = ui.isAudioOnlyMode,
                showMoreVideosOverlay = ui.showMoreVideosOverlay
            )
        ) {
            ui.isIdlePauseOverlayVisible = true
            ui.controlsVisible = false
        }
    }

    // Transient HUD auto-dismissers
    LaunchedEffect(ui.seekIndicatorText, ui.seekIndicatorToken) {
        if (ui.seekIndicatorText != null) {
            delay(650L)
            ui.seekIndicatorText = null
            ui.seekIndicatorCumulativeSec = 0
        }
    }
    LaunchedEffect(ui.isDraggingHud, ui.hudReleaseToken) {
        if (!ui.isDraggingHud && ui.isPlayerHudVisible) {
            delay(650L)
            ui.isPlayerHudVisible = false
        }
    }
    LaunchedEffect(ui.showUnlockPill, ui.unlockPillToken) {
        if (ui.showUnlockPill) {
            delay(2500L)
            ui.showUnlockPill = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds()
            .onSizeChanged { ui.viewportSize = it }
    ) {
        if (ui.isAudioOnlyMode && !ui.isInPip) {
            AudioOnlyVisualizerSurface(
                video = currentVideo,
                isPlaying = isPlaying,
                isLandscape = ui.isLandscape,
                onSwitchToVideo = {
                    ui.isAudioOnlyMode = false
                    VideoAudioModeController.applyAudioOnlyTrackMode(exoPlayer, false)
                    GlimpsePlaybackService.stopService(context)
                    if (isPlaying) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            )
        } else {
            // Core Media3 PlayerView surface with pinch zoom + forced aspect ratio (full-bleed FIT with zero zoom/crop in PiP)
            val surfaceContainerModifier = if (ui.isInPip) {
                Modifier
                    .align(Alignment.Center)
                    .fillMaxSize()
            } else {
                Modifier
                    .align(Alignment.Center)
                    .let { base ->
                        val ratio = ui.aspectOption.forcedRatio
                        if (ratio != null) base.aspectRatio(ratio) else base.fillMaxSize()
                    }
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInWindow()
                        if (b.width > 0f && b.height > 0f) {
                            val containerRect = android.graphics.Rect(
                                b.left.roundToInt(),
                                b.top.roundToInt(),
                                b.right.roundToInt(),
                                b.bottom.roundToInt()
                            )
                            ui.playerContainerWindowRect = containerRect
                            ui.videoSurfaceBounds = PipController.computeFittedVideoSourceRectHint(
                                containerLeft = containerRect.left,
                                containerTop = containerRect.top,
                                containerRight = containerRect.right,
                                containerBottom = containerRect.bottom,
                                videoWidth = videoWidth,
                                videoHeight = videoHeight
                            ) ?: containerRect
                        }
                    }
                    .graphicsLayer {
                        scaleX = animatedZoomScale
                        scaleY = animatedZoomScale
                        translationX = animatedPanX
                        translationY = animatedPanY
                    }
            }

            LaunchedEffect(
                ui.playerViewRef,
                selectedQuality,
                videoWidth,
                videoHeight,
                downscaleBlurRadiusPx,
                ui.isInPip
            ) {
                val surface = ui.playerViewRef?.videoSurfaceView ?: return@LaunchedEffect
                val (bufW, bufH) = RealVideoQualitySurface.applyBufferScaleToSurfaceView(
                    videoSurfaceView = surface,
                    selected = selectedQuality,
                    nativeWidth = videoWidth,
                    nativeHeight = videoHeight,
                    blurRadiusPx = downscaleBlurRadiusPx,
                    isInPip = ui.isInPip
                )
                if (bufW > 0 && bufH > 0 && activeBufferSize != (bufW to bufH)) {
                    activeBufferSize = bufW to bufH
                }
            }
            LaunchedEffect(ui.playerViewRef, ui.subtitleTextSize) {
                ui.playerViewRef?.subtitleView?.setFixedTextSize(
                    TypedValue.COMPLEX_UNIT_SP,
                    ui.subtitleTextSize.spValue
                )
            }
            LaunchedEffect(ui.aspectOption, ui.isInPip, configOrientation) {
                ui.playerViewRef?.requestLayout()
            }
            Box(modifier = surfaceContainerModifier) {
                AndroidView(
                    factory = { ctx ->
                        UniversalPlayerFactory.inflateTexturePlayerView(
                            context = ctx,
                            resizeMode = if (ui.isInPip) {
                                androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                            } else {
                                ui.aspectOption.resizeMode
                            },
                            shutterColor = android.graphics.Color.BLACK,
                            keepContentOnReset = true
                        ).apply {
                            subtitleView?.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, ui.subtitleTextSize.spValue)
                            player = exoPlayer
                            ui.playerViewRef = this
                        }
                    },
                    update = { view ->
                        val targetResize = if (ui.isInPip) {
                            androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
                        } else {
                            ui.aspectOption.resizeMode
                        }
                        if (view.resizeMode != targetResize) {
                            view.resizeMode = targetResize
                            view.requestLayout()
                        }
                        if (view.keepScreenOn != isPlaying) view.keepScreenOn = isPlaying
                        if (view.player !== exoPlayer) view.player = exoPlayer
                        if (ui.playerViewRef !== view) ui.playerViewRef = view
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .align(Alignment.Center)
                )
            }
        }

        // Interactive Paused-Frame OCR Overlay (Copy / Translate / Open Link when paused)
        PausedFrameOcrOverlay(
            visible = !isPlaying && playbackError == null && !ui.isIdlePauseOverlayVisible && !ui.isScrubbing && !ui.isLocked && !ui.isInPip && !ui.isAudioOnlyMode &&
                ui.activeSheet == PlayerOverlaySheet.NONE && !ui.showMoreVideosOverlay,
            videoUri = activeUri,
            filePath = activeFilePath,
            pausedPositionMs = positionMs,
            modifier = Modifier.zIndex(8f)
        )

        val idleChapterTitle = remember(videoChapters, positionMs) {
            VideoChapterMath.findActiveChapter(videoChapters, positionMs)?.title
        }
        val idleDigestSummary = remember(aiCaptionCues, videoChapters) {
            if (aiCaptionCues.isEmpty()) null
            else {
                VideoDigestSummarizer.extractKeyTakeaways(
                    cues = aiCaptionCues,
                    chapters = videoChapters,
                    maxBullets = 2
                ).joinToString(" • ") { it.summaryText }.takeIf { it.isNotBlank() }
            }
        }
        CinematicIdlePauseOverlay(
            visible = (ui.isIntroMetadataVisible || ui.controlsVisible || ui.isIdlePauseOverlayVisible) &&
                playbackError == null &&
                ui.activeSheet == PlayerOverlaySheet.NONE &&
                !ui.isInPip &&
                !ui.isAudioOnlyMode &&
                !ui.isLocked &&
                !ui.showMoreVideosOverlay,
            isLandscape = ui.isLandscape,
            filename = activeTitle,
            folderName = currentVideo.bucketName,
            dateAdded = currentVideo.dateAdded,
            activeChapterTitle = idleChapterTitle,
            resolutionLabel = techSpec.resolutionLabel,
            frameRate = videoFrameRate,
            durationMs = durationMs,
            codecLabel = techSpec.codecLabel,
            sizeBytes = activeSizeBytes,
            privateNote = idlePrivateNote,
            digestSummary = idleDigestSummary,
            isSafeViewLocked = ui.isSafeViewLocked,
            resolvedTitleArt = resolvedTitleArt,
            exitFadeMs = CinematicIdlePausePolicy.INTRO_EXIT_FADE_MS,
            modifier = Modifier.zIndex(9f)
        )

        // Gesture layer: 2-finger pinch zoom (1.0x..8.0x + "Zoomed to fill" snap) & bounded pan + edge swipes + 3-zone double-tap
        VideoPlayerGestureOverlayBox(
            ui = ui,
            playlistCount = effectivePlaylist.size,
            fillScale = fillScale,
            exoPlayer = exoPlayer,
            audioManager = audioManager,
            activity = activity,
            context = context,
            haptic = haptic,
            durationMs = durationMs,
            getLatestDurationMs = { latestDurationMs },
            onUpdatePositionMs = { positionMs = it },
            onDoubleTapSeek = { deltaMs ->
                skipBy(deltaMs)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            },
            onTogglePlayPause = togglePlayPause,
            modifier = Modifier.zIndex(12f)
        )

        if (isBuffering && playbackError == null && !ui.isInPip) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color.White,
                strokeWidth = 3.dp
            )
        }

        if (ui.isLocked && ui.showUnlockPill && !ui.isInPip && !ui.isSafeViewLocked) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 36.dp)
                    .clip(CircleShape)
                    .background(Color(0xEB111116))
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                    .clickable {
                        ui.isLocked = false
                        ui.showUnlockPill = false
                        ui.controlsVisible = true
                    }
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.LockOpen, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Tap to unlock controls",
                        style = MaterialTheme.typography.labelLarge.copy(color = Color.White, fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }

        // Error state banner if unsupported/corrupt — mutually exclusive with center controls & metadata
        if (!ui.isInPip && ui.activeSheet == PlayerOverlaySheet.NONE) {
            playbackError?.let { msg ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(48f)
                        .background(Color.Black.copy(alpha = 0.72f))
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .displayCutoutPadding()
                            .padding(start = 14.dp, top = 12.dp)
                    ) {
                        PlayerGlassCircleButton(
                            icon = AppIcons.ArrowBack,
                            size = 38.dp,
                            onClick = exitPlayer
                        )
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(horizontal = 24.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color(0xF5141416))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Could not decode video", color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = msg,
                            color = Color.White.copy(alpha = 0.76f),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = {
                                val resumeAt = exoPlayer.currentPosition.coerceAtLeast(0L)
                                playbackError = null
                                isBuffering = true
                                cloudRecoveryAttempted = false
                                if (!cloudOwnerSubId.isNullOrBlank()) {
                                    forceRefreshAndPrepareCloudVideo(resumeAt)
                                } else {
                                    exoPlayer.prepare()
                                    exoPlayer.playWhenReady = true
                                }
                            }) { Text("Retry", color = Color.White) }
                            val altMode = if (ui.decoderMode == VideoDecoderMode.SOFTWARE) {
                                VideoDecoderMode.AUTO
                            } else {
                                VideoDecoderMode.SOFTWARE
                            }
                            TextButton(onClick = {
                                playbackError = null
                                isBuffering = true
                                ui.pendingDecoderRestorePosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                ui.pendingDecoderRestorePlaying = true
                                ui.decoderMode = altMode
                                ui.showStatusToast("Decoder: ${altMode.badge}")
                            }) {
                                Text(
                                    text = if (altMode == VideoDecoderMode.SOFTWARE) "Try SW Decoder" else "Try Auto",
                                    color = Color(0xFF38BDF8)
                                )
                            }
                            TextButton(onClick = {
                                runCatching {
                                    val extIntent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(activeUri, "video/*")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(extIntent, "Open in External App"))
                                }
                            }) { Text("External App", color = Color.White) }
                        }
                    }
                }
            }
        }

        // Synchronized On-Device AI Auto-Captions / Translated Subtitle Overlay (stays visible even when HUD fades)
        val cueBottomOffset by animateDpAsState(
            targetValue = if (ui.controlsVisible && !ui.isLocked && !ui.showMoreVideosOverlay) 168.dp else 44.dp,
            label = "ai_caption_bottom_offset"
        )
        val visibleCue = activeAiCueText
        val dualBaseCues = aiCaptionCues.ifEmpty { loadedExternalCues }
        if (dualSubtitlesEnabled && !ui.isInPip && !ui.isAudioOnlyMode && dualBaseCues.isNotEmpty()) {
            DualSubtitleOverlay(
                enabled = true,
                positionMs = positionMs,
                subtitleDelayMs = subtitleDelayMs,
                primaryCues = dualBaseCues,
                secondaryCues = secondarySubtitleCues.ifEmpty { dualBaseCues },
                controlsVisible = ui.controlsVisible && !ui.isLocked && !ui.showMoreVideosOverlay,
                isSkipPillVisible = activeSkipSegment != null,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        } else if (isAiCaptionsEnabled && !ui.isInPip && !ui.isAudioOnlyMode && !visibleCue.isNullOrBlank()) {
            SingleAiCaptionOverlay(
                visibleCue = visibleCue,
                subtitleSizeSp = ui.subtitleTextSize.spValue,
                bottomOffset = cueBottomOffset
            )
        }

        // Full AMOLED Liquid Glass Controls HUD (hidden cleanly while error card or utility sheet is open)
        if (playbackError == null && ui.activeSheet == PlayerOverlaySheet.NONE) {
            VideoPlayerControlsHudOverlay(
            ui = ui,
            activeTitle = activeTitle,
            activeUri = activeUri,
            filePath = filePath,
            sizeBytes = sizeBytes,
            cloudMediaId = cloudMediaId,
            currentVideo = currentVideo,
            activeSeriesEpisode = activeSeriesEpisode,
            badgeSummary = techSpec.badgeSummary,
            selectedQuality = selectedQuality,
            canRenameVideo = canRenameVideo,
            isPrivateVaultPlayback = isPrivateVaultPlayback,
            safeViewLockFeatureEnabled = safeViewLockFeatureEnabled,
            isPortraitVideo = isPortraitVideo,
            isFavorite = isFavorite,
            isSaved = isSaved,
            canEdit = onEditVideoClick != null,
            hasPreviousVideo = hasPreviousVideo,
            hasNextVideo = hasNextVideo,
            hasMoreVideos = effectivePlaylist.size > 1,
            positionMs = positionMs,
            durationMs = durationMs,
            isEnded = isEnded,
            isPlaying = isPlaying,
            scrubRevision = scrubRevision,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            videoChapters = videoChapters,
            loopingChapterIndex = loopingChapterIndex,
            isAiCaptionsEnabled = isAiCaptionsEnabled,
            isAiDubbingEnabled = isAiDubbingEnabled,
            externalSubtitleName = externalSubtitleName,
            audioDelayMs = audioDelayMs,
            subtitleDelayMs = subtitleDelayMs,
            abLoopRange = abLoopRange,
            videoBookmarks = videoBookmarks,
            scrubThumbnailProvider = scrubThumbnailProvider,
            exoPlayer = exoPlayer,
            audioManager = audioManager,
            activity = activity,
            context = context,
            haptic = haptic,
            scope = scope,
            userPrefs = userPrefs,
            repository = repository,
            sensorAutoRotateController = sensorAutoRotateController,
            onBack = exitPlayer,
            onPrevious = playPrevious,
            onNext = playNext,
            onSkipBy = skipBy,
            onTogglePlayPause = { togglePlayPause() },
            onOpenEpisodes = {
                ui.showMoreVideosOverlay = false
                ui.activeSheet = PlayerOverlaySheet.EPISODES
            },
            onEditVideoClick = onEditVideoClick,
            onUpdatePositionMs = { positionMs = it },
            onTriggerHeartBurst = {
                lastObservedFavVideoKey = activeUri.toString()
                lastObservedFavVideoState = true
                videoHeartBurstToken += 1
            },
            modifier = Modifier
                .fillMaxSize()
                .zIndex(20f)
        )
        }

        // Local-Only VIDEO_EPISODES extension trigger pill & side drawer (extracted to keep method size small)
        LocalEpisodesExtensionOverlay(
            currentVideo = currentVideo,
            allVideosPool = (allDeviceVideos + dynamicPlaylist).distinctBy { it.uri.toString() },
            activeUriString = activeUri.toString(),
            controlsVisible = ui.controlsVisible,
            showOverlayAllowed = playbackError == null && ui.activeSheet == PlayerOverlaySheet.NONE && !ui.isInPip,
            onSelectVideo = { selectedVideo ->
                val existingIdx = dynamicPlaylist.indexOfFirst { it.uri.toString() == selectedVideo.uri.toString() }
                if (existingIdx >= 0) {
                    currentIndex = existingIdx
                } else {
                    dynamicPlaylist.add(selectedVideo)
                    currentIndex = dynamicPlaylist.lastIndex
                }
            }
        )

        // Smart Intro / Music / Outro Skip Pill (Bottom-Right Above Seekbar)
        SkipSegmentOverlay(
            segment = activeSkipSegment,
            visible = activeSkipSegment != null && !ui.isLocked && !ui.isInPip && !ui.isAudioOnlyMode && !ui.showMoreVideosOverlay,
            onSkipClick = { seg ->
                dismissedSkipKeys = dismissedSkipKeys + SkipSegmentPolicy.segmentUniqueKey(seg)
                exoPlayer.seekTo(seg.endMs)
                positionMs = seg.endMs
                showStatusToast(seg.type.autoSkipToast)
            },
            onDismissClick = { seg ->
                dismissedSkipKeys = dismissedSkipKeys + SkipSegmentPolicy.segmentUniqueKey(seg)
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(
                    end = 16.dp,
                    bottom = if (ui.controlsVisible) 168.dp else 36.dp
                )
        )

        // Transient gesture HUD pills (2x boost, Zoom pill + "Zoomed to fill", ±15s, Brightness, Volume)
        if (ui.isLongPressBoosted && !ui.isInPip) {
            GlassHudPill(
                icon = Icons.Outlined.FastForward,
                label = "2.0x Speed",
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 64.dp)
            )
        }
        ZoomableResetPill(
            zoomScale = animatedZoomScale,
            visible = animatedZoomScale > 1.01f && !ui.isInPip && !ui.isAudioOnlyMode && !ui.isLocked,
            onResetClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                resetZoomTransform()
            },
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 16.dp, top = if (ui.controlsVisible) 66.dp else 16.dp)
        )
        VideoPlayerZoomBadge(
            visible = (animatedZoomScale > 1.01f || ui.showZoomedToFillBadge) && !ui.isInPip && !ui.isAudioOnlyMode && !ui.isLocked,
            animatedZoomScale = animatedZoomScale,
            showZoomedToFillBadge = ui.showZoomedToFillBadge,
            topPadding = when {
                ui.isLongPressBoosted -> 108.dp
                ui.controlsVisible -> 66.dp
                else -> 16.dp
            },
            onResetClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                resetZoomTransform()
            },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
        )
        if (!ui.isInPip) {
            ui.seekIndicatorText?.let { label ->
                val isBack = label.startsWith("-")
                val isForward = label.startsWith("+")
                val hudAlignment = when {
                    isBack -> Alignment.CenterStart
                    isForward -> Alignment.CenterEnd
                    else -> Alignment.Center
                }
                val hudIcon = when {
                    isBack -> Icons.Outlined.FastRewind
                    isForward -> Icons.Outlined.FastForward
                    label == "Pause" -> Icons.Outlined.Pause
                    else -> Icons.Outlined.PlayArrow
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(hudAlignment)
                        .padding(horizontal = 24.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color(0x52FFFFFF), Color(0x00FFFFFF))
                            )
                        )
                        .padding(18.dp)
                ) {
                    GlassHudPill(
                        icon = hudIcon,
                        label = label
                    )
                }
            }
        }
        BrightnessVolumeHudPill(
            state = ui.playerHudState,
            visible = ui.isPlayerHudVisible && !ui.isInPip && !ui.isLocked,
            modifier = Modifier.align(Alignment.Center)
        )

        // Centered transient Liquid Glass feedback toast pill
        AnimatedVisibility(
            visible = ui.statusToastText != null && !ui.isInPip && !ui.isPlayerHudVisible,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.94f, animationSpec = tween(150)),
            exit = fadeOut(tween(200)) + scaleOut(targetScale = 0.94f, animationSpec = tween(200)),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xE60E0E12))
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.12f))
                        ),
                        shape = CircleShape
                    )
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = ui.statusToastText.orEmpty(),
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }

        // YouTube-style Autoplay 3-Second Up Next Countdown Card
        val nextVideoItem = nextSeriesEpisode?.video
            ?: if (hasNextVideo) dynamicPlaylist.getOrNull(currentIndex + 1) else null
        VideoPlayerUpNextCard(
            visible = ui.autoplayCountdownSec != null && nextVideoItem != null && !ui.isInPip && !ui.showMoreVideosOverlay,
            countdownSec = ui.autoplayCountdownSec ?: 0,
            upcomingFilename = (nextVideoItem ?: currentVideo).filename,
            onCancel = { ui.autoplayCountdownSec = null },
            onPlayNow = {
                ui.autoplayCountdownSec = null
                playNext()
            },
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 24.dp)
        )

        // YouTube-style Landscape "More Videos / Up Next" Swipe-Up Overlay Drawer
        LandscapeMoreVideosOverlay(
            visible = ui.showMoreVideosOverlay && !ui.isInPip && !ui.isLocked && effectivePlaylist.size > 1,
            currentVideo = currentVideo,
            playlistVideos = effectivePlaylist,
            videoProgressMap = videoProgressMap,
            autoplayEnabled = autoplayEnabled,
            onToggleAutoplay = {
                scope.launch {
                    userPrefs.setVideoAutoplayEnabled(!autoplayEnabled)
                }
            },
            onSelectVideo = { idx, _ ->
                if (idx in effectivePlaylist.indices && idx != currentIndex) {
                    persistProgressSnapshot(
                        activeUri.toString(),
                        exoPlayer.currentPosition,
                        maxOf(durationMs, exoPlayer.duration.coerceAtLeast(0L)),
                        currentIndex
                    )
                    exoPlayer.seekTo(idx, 0L)
                    exoPlayer.playWhenReady = true
                    currentIndex = idx
                    positionMs = 0L
                }
                ui.showMoreVideosOverlay = false
            },
            onDismiss = { ui.showMoreVideosOverlay = false }
        )

        VideoPlayerTransientStudyAndResumePills(
            isCurrentlySkippingSilence = isCurrentlySkippingSilence,
            isInPip = ui.isInPip,
            isScrubbing = ui.isScrubbing,
            controlsVisible = ui.controlsVisible,
            isLocked = ui.isLocked,
            sharpFrameToast = ui.sharpFrameToast,
            resumedFromToastMs = resumedFromToastMs,
            onDismissSharpFrame = { ui.sharpFrameToast = null },
            onStartOver = {
                exoPlayer.seekTo(0L)
                positionMs = 0L
                resumedFromToastMs = null
                clearedByStartOver = true
                resolvedProgressDao.clearProgressAsync(activeUri.toString())
            }
        )

        // Floating 3-second Frosted Liquid Glass "Rotate" prompt when Auto-Rotate Video is OFF
        VideoPlayerRotatePromptPill(
            visible = ui.showManualRotatePrompt && playbackError == null && ui.activeSheet == PlayerOverlaySheet.NONE &&
                !ui.isInPip && !ui.isSafeViewLocked && !ui.isOrientationLocked && !ui.isAudioOnlyMode && !ui.showMoreVideosOverlay,
            bottomPadding = if (ui.controlsVisible && !ui.isLocked) 156.dp else 32.dp,
            onRotateClick = {
                val target = ui.manualRotatePromptTarget
                ui.showManualRotatePrompt = false
                applyOrientation(target.toRequestedOrientation(), target.isLandscapeZone())
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .zIndex(40f)
        )

        // Thumb-Zone Haptic Edge-Dial Scrubber (±1s..±30s) & Auto-Rewind 3s Resume Toast
        ThumbZoneEdgeDialOverlay(
            visible = !ui.isLocked &&
                playbackError == null &&
                !ui.isSafeViewLocked &&
                !ui.isInPip &&
                !ui.isAudioOnlyMode &&
                !ui.showMoreVideosOverlay &&
                ui.activeSheet == PlayerOverlaySheet.NONE &&
                durationMs > 0L,
            currentPositionMs = positionMs,
            durationMs = durationMs,
            onCommitSeekMs = { targetMs ->
                exoPlayer.seekTo(targetMs)
                positionMs = targetMs
                ui.markPlayerInteraction()
                ui.controlsResetToken += 1
            },
            onInteraction = {
                ui.markPlayerInteraction()
                ui.controlsResetToken += 1
            },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .zIndex(38f)
        )

        val activeProxyProgress = fullscreenProxyProgress
        if (activeProxyProgress != null && !ui.isInPip && !ui.isSafeViewLocked) {
            val pct = (activeProxyProgress * 100f).roundToInt().coerceIn(0, 100)
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(top = 62.dp, end = 16.dp)
                    .zIndex(42f)
                    .clip(CircleShape)
                    .background(Color(0xFF141824).copy(alpha = 0.88f))
                    .border(0.75.dp, Color(0xFFA78BFA).copy(alpha = 0.48f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    progress = { activeProxyProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = Color(0xFFA78BFA),
                    trackColor = Color.White.copy(alpha = 0.16f)
                )
                Text(
                    text = "Optimizing ${fullscreenProxyTargetLabel ?: "HD"}… $pct%",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Cancel quality proxy optimization",
                    tint = Color.White.copy(alpha = 0.78f),
                    modifier = Modifier
                        .size(15.dp)
                        .clip(CircleShape)
                        .clickable { cancelFullscreenProxyTranscode() }
                )
            }
        }

        AutoRewindResumeToastPill(
            visible = showAutoRewindToast && !ui.isInPip,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 62.dp)
                .zIndex(42f)
        )

        // 4-Stage Kinetic Heart Burst + Light Pink Edge Lighting when favoriting a video
        com.example.photo.ui.screens.viewer.AmbientEdgeLightOverlay(
            triggerToken = videoHeartBurstToken,
            enabled = ambientLightEffectEnabled && !ui.isInPip && !ui.isSafeViewLocked,
            modifier = Modifier.zIndex(50f)
        )
        val videoCollectorBottomPaddingDp = if (ui.isLandscape) 86 else 136
        com.example.photo.ui.screens.viewer.HeartBurstOverlay(
            burstToken = videoHeartBurstToken,
            burstOriginInRoot = null,
            isFavorite = isFavorite,
            ambientLightEffectEnabled = ambientLightEffectEnabled,
            onToggleFavoriteFromPill = {},
            showSettledPill = false,
            modifier = Modifier.zIndex(51f)
        )
        com.example.photo.ui.screens.viewer.NeonHeartRippleOverlay(
            burstToken = videoHeartBurstToken,
            burstOriginInRoot = null,
            isFavorite = isFavorite,
            enabled = neonHeartRippleEnabled && !ui.isInPip && !ui.isSafeViewLocked,
            onToggleFavoriteFromPill = {},
            showSettledPill = false,
            pillBottomPaddingDp = 28,
            collectorState = videoHeartCollectorState,
            collectorBottomPaddingDp = videoCollectorBottomPaddingDp,
            modifier = Modifier.zIndex(52f)
        )
        if (!ui.isInPip && !ui.isSafeViewLocked) {
            com.example.photo.ui.screens.viewer.HeartCollectorDock(
                state = videoHeartCollectorState,
                bottomPaddingDp = videoCollectorBottomPaddingDp,
                modifier = Modifier.zIndex(53f)
            )
        }

        // Landscape right-edge horizontal pull-left trigger to open Cross-Folder `Episodes list` drawer
        if (ui.isLandscape &&
            activeSeriesGroup != null &&
            !ui.isLocked &&
            !ui.isSafeViewLocked &&
            !ui.isInPip &&
            ui.activeSheet != PlayerOverlaySheet.EPISODES
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(24.dp)
                    .fillMaxHeight(0.65f)
                    .zIndex(39f)
                    .pointerInput(activeSeriesGroup.seriesKey) {
                        var totalPullX = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { totalPullX = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                totalPullX += dragAmount
                                if (totalPullX < -28f) {
                                    ui.activeSheet = PlayerOverlaySheet.EPISODES
                                    totalPullX = 0f
                                }
                            }
                        )
                    }
            )
        }

        // Cross-Folder Slide-Over `Episodes list` Drawer & Portrait Sheet (`103146.jpg`)
        SeriesEpisodesOverlayHost(
            visible = ui.activeSheet == PlayerOverlaySheet.EPISODES && !ui.isSafeViewLocked && !ui.isInPip,
            isLandscape = ui.isLandscape,
            seriesGroup = activeSeriesGroup,
            activeVideoUriString = activeUri.toString(),
            useCinemaDarkSurface = true,
            onSelectEpisode = { episode ->
                ui.activeSheet = PlayerOverlaySheet.NONE
                playSeriesEpisode(episode)
            },
            onDismiss = { ui.activeSheet = PlayerOverlaySheet.NONE }
        )

        // Top-most zIndex(50f) Safe-View Lock Overlay Pill & Back-Press Prompt Banner
        // Placed last in top-level Box so video surface gesture/HUD layers never swallow unlock taps
        com.example.photo.ui.screens.viewer.SafeViewLockedOverlayPill(
            visible = ui.isSafeViewLocked && !ui.isInPip,
            revealToken = ui.safeViewRevealToken,
            onUnlockClick = {
                ui.safeViewRevealToken += 1
                com.example.photo.engine.security.BiometricUnlockHelper.requestViewerUnlock(
                    context = context,
                    activity = activity,
                    onLaunchKeyguardCredentialIntent = { intent ->
                        runCatching { safeViewKeyguardLauncher.launch(intent) }
                            .onFailure { showStatusToast("Device credential unavailable") }
                    },
                    onSuccess = {
                        ui.isSafeViewLocked = false
                        ui.isLocked = false
                        ui.showSafeViewBackPrompt = false
                        com.example.photo.ui.screens.viewer.SafeViewLockController.stopLockTaskSafe(activity)
                        if (!ui.isOrientationLocked) {
                            sensorAutoRotateController.resetLastDispatched()
                        }
                        ui.controlsVisible = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showStatusToast("Safe-View unlocked")
                    },
                    onFailure = { msg ->
                        ui.safeViewRevealToken += 1
                        showStatusToast(msg)
                    }
                )
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .zIndex(50f)
        )
        com.example.photo.ui.screens.viewer.SafeViewLockedPromptBanner(
            visible = ui.isSafeViewLocked && ui.showSafeViewBackPrompt && !ui.isInPip,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .zIndex(50f)
        )

        // Liquid Glass Sub-Dialogs & Tier-2 More Sheet (strictly hidden inside PiP, above all HUD/Edge layers)
        if (!ui.isInPip) {
            if (ui.activeSheet != PlayerOverlaySheet.NONE) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .zIndex(49f)
                ) {
                VideoPlayerOverlaySheets(
            ui = ui,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            availableTrackShortEdges = availableTrackShortEdges,
            selectedQuality = selectedQuality,
            selectedWatchQualityChoice = selectedWatchQualityChoice,
            fullscreenProxyProgress = fullscreenProxyProgress,
            fullscreenProxyTargetLabel = fullscreenProxyTargetLabel,
            fullscreenProxyError = fullscreenProxyError,
            onSelectWatchQualityChoice = applyFullscreenWatchQualityChoice,
            onCancelFullscreenProxy = cancelFullscreenProxyTranscode,
            activeBufferSize = activeBufferSize,
            onApplyVideoQualitySelection = applyVideoQualitySelection,
            autoplayEnabled = autoplayEnabled,
            autoSkipIntroOutro = autoSkipIntroOutro,
            autoSkipSponsors = autoSkipSponsors,
            autoRotateVideoEnabled = autoRotateVideoEnabled,
            playlistCount = effectivePlaylist.size,
            techSpec = techSpec,
            sampleMimeType = sampleMimeType,
            activeUri = activeUri,
            resolvedStreamUri = resolvedStreamUri,
            activeTitle = activeTitle,
            activeFilePath = activeFilePath,
            activeSizeBytes = activeSizeBytes,
            currentVideoId = currentVideo.id,
            currentVideoDateAdded = currentVideo.dateAdded,
            durationMs = durationMs,
            positionMs = positionMs,
            isVideoPaused = !isPlaying,
            canRenameVideo = canRenameVideo,
            isPrivateVaultPlayback = isPrivateVaultPlayback,
            cloudOwnerSubId = cloudOwnerSubId,
            onEditVideoClick = onEditVideoClick,
            onHideVideo = onHideVideo,
            exoPlayer = exoPlayer,
            externalSubtitleUri = externalSubtitleUri,
            externalSubtitleName = externalSubtitleName,
            audioDelayMs = audioDelayMs,
            subtitleDelayMs = subtitleDelayMs,
            audioDelayProcessor = audioDelayProcessor,
            dubJob = dubJob,
            dubMixer = dubMixer,
            isAiCaptionsEnabled = isAiCaptionsEnabled,
            aiCaptionCues = aiCaptionCues,
            loadedExternalCues = loadedExternalCues,
            selectedCaptionSpeechLang = selectedCaptionSpeechLang,
            sourceTranslateLangCode = sourceTranslateLangCode,
            targetTranslateLangCode = targetTranslateLangCode,
            captionProgress = captionProgress,
            isTranslatedSubtitlesActive = isTranslatedSubtitlesActive,
            isAiDubbingEnabled = isAiDubbingEnabled,
            dubSourceLangCode = dubSourceLangCode,
            dubTargetLangCode = dubTargetLangCode,
            dubVoiceGender = dubVoiceGender,
            dubOriginalBgmVolume = dubOriginalBgmVolume,
            dubProgress = dubProgress,
            dubCues = dubCues,
            dualSubtitlesEnabled = dualSubtitlesEnabled,
            secondarySubtitleLangCode = secondarySubtitleLangCode,
            videoChapters = videoChapters,
            loopingChapterIndex = loopingChapterIndex,
            isGeneratingChapters = isGeneratingChapters,
            abLoopRange = abLoopRange,
            videoBookmarksCount = videoBookmarks.size,
            selectedLutPreset = selectedLutPreset,
            safeViewLockFeatureEnabled = safeViewLockFeatureEnabled,
            context = context,
            activity = activity,
            scope = scope,
            userPrefs = userPrefs,
            appPrefs = appPrefs,
            videoChapterRepository = videoChapterRepository,
            sensorAutoRotateController = sensorAutoRotateController,
            haptic = haptic,
            onLaunchExternalSubtitlePicker = { externalSubtitleLauncher.launch(arrayOf("*/*")) },
            onApplyExternalSubtitleToPlayer = applyExternalSubtitleToPlayer,
            onStartAutoGenerateCaptions = startAutoGenerateCaptions,
            onStartTranslateSubtitles = startTranslateSubtitles,
            onCancelCaptionJob = cancelCaptionJob,
            onStartAiDubbing = startAiDubbing,
            onCancelDubbingJob = cancelDubbingJob,
            onUpdatePositionMs = { positionMs = it },
            onDisableAiDubbing = { isAiDubbingEnabled = false },
            onDisableAiCaptionsAndTranslation = {
                isAiCaptionsEnabled = false
                isTranslatedSubtitlesActive = false
            },
            onClearExternalSubtitle = {
                externalSubtitleUri = null
                externalSubtitleName = null
            },
            onUpdateAudioDelayMs = { audioDelayMs = it },
            onUpdateSubtitleDelayMs = { subtitleDelayMs = it },
            onUpdateDubBgmVolume = { dubOriginalBgmVolume = it },
            onUpdateDualSubtitles = { dualSubtitlesEnabled = it },
            onUpdateSecondaryLang = { secondarySubtitleLangCode = it },
            onUpdateSkipSilences = { enabled -> if (!enabled) isCurrentlySkippingSilence = false },
            onUpdateGeneratingChapters = { isGeneratingChapters = it },
            onUpdateVideoChapters = { videoChapters = it },
            onUpdateLoopingChapterIndex = { loopingChapterIndex = it },
            onUpdateAbLoopRange = { abLoopRange = it },
            onUpdateLutPreset = { selectedLutPreset = it },
            onWatermarkSaved = onWatermarkSaved
        )
            }
        }

        if (ui.showAddBookmarkDialog) {
            VideoPlayerAddBookmarkDialog(
                timestampMs = ui.bookmarkPendingTsMs,
                draftNote = ui.bookmarkDraftNote,
                onDraftNoteChange = { ui.bookmarkDraftNote = it },
                onConfirmBookmark = { note ->
                    ui.showAddBookmarkDialog = false
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            bookmarkDao.insertBookmark(
                                mediaStoreId = currentVideo.id,
                                videoUri = activeUri.toString(),
                                timestampMs = ui.bookmarkPendingTsMs,
                                noteText = note
                            )
                        }
                        videoBookmarks = withContext(Dispatchers.IO) {
                            bookmarkDao.getBookmarksForVideo(activeUri.toString(), currentVideo.id)
                        }
                        showStatusToast("Pinned bookmark: $note")
                    }
                },
                onDismiss = { ui.showAddBookmarkDialog = false }
            )
        }

        if (ui.showRenameVideoDialog) {
            VideoPlayerRenameDialog(
                activeUri = activeUri,
                activeFilePath = activeFilePath,
                activeTitle = activeTitle,
                effectivePlaylist = effectivePlaylist,
                onConfirmRename = { requestedBase ->
                    ui.showRenameVideoDialog = false
                    when (
                        val res = repository.renameVideoItem(
                            videoUri = activeUri,
                            currentFilename = activeTitle,
                            filePath = activeFilePath,
                            requestedBaseName = requestedBase,
                            commitAfterPermission = false
                        )
                    ) {
                        is MediaRepository.MediaRenameResult.Success -> {
                            val uriKey = activeUri.toString()
                            val updatedPath = MediaRenameRepository.computeUpdatedFilePath(
                                oldFilePath = activeFilePath,
                                oldFilename = activeTitle,
                                newFilename = res.newFilename
                            )
                            renamedTitlesByUri = renamedTitlesByUri + (uriKey to res.newFilename)
                            if (!updatedPath.isNullOrBlank()) {
                                renamedPathsByUri = renamedPathsByUri + (uriKey to updatedPath)
                            }
                            showStatusToast("Renamed to ${res.newFilename}")
                        }
                        is MediaRepository.MediaRenameResult.RequiresWritePermission -> {
                            ui.pendingVideoRenameBase = requestedBase
                            videoRenamePermissionLauncher.launch(
                                IntentSenderRequest.Builder(res.intentSender).build()
                            )
                        }
                        is MediaRepository.MediaRenameResult.Failed -> {
                            showStatusToast(res.message)
                        }
                    }
                },
                onDismiss = { ui.showRenameVideoDialog = false }
            )
        }
        }
    }
}

@Composable
private fun VideoPlayerRotatePromptPill(
    visible: Boolean,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onRotateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + slideInVertically(initialOffsetY = { it / 2 }),
        exit = fadeOut(tween(180)) + slideOutVertically(targetOffsetY = { it / 2 }),
        modifier = modifier
            .navigationBarsPadding()
            .padding(end = 16.dp, bottom = bottomPadding)
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xE8101218))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.16f))
                    ),
                    shape = CircleShape
                )
                .clickable(onClick = onRotateClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.ScreenRotation,
                contentDescription = "Rotate screen",
                tint = Color(0xFF7DD3FC),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Rotate",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            )
        }
    }
}

@Composable
internal fun VideoPlayerInfoDialog(
    activeTitle: String,
    activeUri: Uri,
    activeFilePath: String,
    activeSizeBytes: Long,
    currentVideoId: Long,
    videoWidth: Int,
    videoHeight: Int,
    durationMs: Long,
    techSpec: com.example.photo.engine.player.VideoTechnicalSpec,
    sampleMimeType: String?,
    canRenameVideo: Boolean,
    canHideVideo: Boolean,
    onRenameClick: () -> Unit,
    onHideClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val sizeMb = if (activeSizeBytes > 0L) String.format(Locale.US, "%.2f MB", activeSizeBytes / (1024.0 * 1024.0)) else "—"
    val resText = if (videoWidth > 0 && videoHeight > 0) "${videoWidth}×${videoHeight}" else "Auto"
    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Stream & Media Specs", color = Color.White, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        SpecInfoLine("Title", activeTitle)
                    }
                    if (canRenameVideo) {
                        Spacer(modifier = Modifier.width(6.dp))
                        TextButton(onClick = onRenameClick) {
                            Icon(
                                imageVector = Icons.Rounded.DriveFileRenameOutline,
                                contentDescription = "Rename",
                                tint = Color(0xFF60A5FA),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Rename", color = Color(0xFF60A5FA), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                SpecInfoLine("Container", techSpec.container)
                SpecInfoLine("Resolution", "$resText (${techSpec.resolutionLabel.ifBlank { "Auto" }})")
                SpecInfoLine("Codec", techSpec.codecLabel.ifBlank { sampleMimeType ?: "FFmpeg / MediaCodec" })
                SpecInfoLine("Aspect Ratio", techSpec.aspectLabel.ifBlank { "Auto" })
                SpecInfoLine("Duration", VideoMediaItem.formatDuration(durationMs))
                SpecInfoLine("Size", sizeMb)
                if (activeFilePath.isNotBlank()) SpecInfoLine("Path", activeFilePath)
                Spacer(modifier = Modifier.height(6.dp))
                com.example.photo.ui.components.MediaAnnotationSection(
                    mediaKey = "video_${activeUri}",
                    mediaId = currentVideoId,
                    isVideo = true
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canHideVideo) {
                    TextButton(onClick = onHideClick) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "Hide",
                            tint = Color(0xFF60A5FA),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Hide", color = Color(0xFF60A5FA), fontWeight = FontWeight.SemiBold)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = Color.White)
                }
            }
        },
        shape = RoundedCornerShape(AppRadii.cardLarge),
        containerColor = Color(0xF00E0E12)
    )
}

@Composable
internal fun VideoPlayerLutSheet(
    isLandscape: Boolean,
    selectedLutPreset: VideoLutPreset,
    isExportingLutVideo: Boolean,
    onSelectPreset: (VideoLutPreset) -> Unit,
    onExportGradedVideo: (VideoLutPreset) -> Unit,
    onDismiss: () -> Unit
) {
    PlayerResponsiveSheetShell(
        isLandscape = isLandscape,
        onDismiss = onDismiss
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "OpenGL Color LUT Presets",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Text(
                    text = "Real-time GPU RgbMatrix shader during playback",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White.copy(alpha = 0.65f)
                    )
                )
            }
            Text(
                text = "Done",
                style = MaterialTheme.typography.labelLarge.copy(
                    color = Color.White.copy(alpha = 0.85f),
                    fontWeight = FontWeight.SemiBold
                ),
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
        VideoLutPreset.entries.forEach { preset ->
            val isSelected = selectedLutPreset == preset
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isSelected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable { onSelectPreset(preset) }
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color(preset.badgeColorHex))
                    )
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color.White,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    )
                }
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Selected",
                        tint = Color(0xFF60A5FA),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        if (selectedLutPreset != VideoLutPreset.ORIGINAL) {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                enabled = !isExportingLutVideo,
                onClick = { onExportGradedVideo(selectedLutPreset) },
                modifier = Modifier.fillMaxWidth().height(44.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
            ) {
                Text(
                    text = if (isExportingLutVideo) "Rendering Graded MP4..." else "Export Graded Copy (MP4)",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
internal fun VideoPlayerAddBookmarkDialog(
    timestampMs: Long,
    draftNote: String,
    onDraftNoteChange: (String) -> Unit,
    onConfirmBookmark: (String) -> Unit,
    onDismiss: () -> Unit
) {
    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Pin Study Bookmark (${VideoMediaItem.formatDuration(timestampMs)})",
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            OutlinedTextField(
                value = draftNote,
                onValueChange = onDraftNoteChange,
                placeholder = { Text("Note (e.g., Formula proof, Key slide)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val note = draftNote.trim().ifBlank {
                        "Bookmark ${VideoMediaItem.formatDuration(timestampMs)}"
                    }
                    onConfirmBookmark(note)
                }
            ) {
                Text("Pin")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Color.White.copy(alpha = 0.7f))
            }
        },
        shape = RoundedCornerShape(AppRadii.cardLarge),
        containerColor = Color(0xF00E0E12)
    )
}

@Composable
internal fun VideoPlayerRenameDialog(
    activeUri: Uri,
    activeFilePath: String,
    activeTitle: String,
    effectivePlaylist: List<VideoMediaItem>,
    onConfirmRename: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val siblingNames = remember(activeUri, activeFilePath, activeTitle, effectivePlaylist) {
        val baseSet = effectivePlaylist
            .filter { it.uri != activeUri }
            .map { it.filename }
            .toMutableSet()
        if (activeFilePath.isNotBlank()) {
            try {
                java.io.File(activeFilePath).parentFile?.list()?.forEach { sibling ->
                    if (sibling != activeTitle) baseSet.add(sibling)
                }
            } catch (_: Exception) {
            }
        }
        baseSet
    }
    com.example.photo.ui.components.MediaRenameDialog(
        currentFilename = activeTitle,
        existingSiblingNames = siblingNames,
        title = "Rename video",
        onConfirmRename = onConfirmRename,
        onDismiss = onDismiss
    )
}

@Composable
private fun VideoPlayerZoomBadge(
    visible: Boolean,
    animatedZoomScale: Float,
    showZoomedToFillBadge: Boolean,
    topPadding: androidx.compose.ui.unit.Dp,
    onResetClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.9f, animationSpec = tween(160)),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.92f, animationSpec = tween(180)),
        modifier = modifier.padding(top = topPadding)
    ) {
        val isZoomed = animatedZoomScale > 1.01f
        val zoomLabel = String.format(Locale.US, "%.1fx", animatedZoomScale.coerceIn(1f, UniversalPlayerFactory.MAX_VIDEO_ZOOM))
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xEB0E0E11))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.44f), Color.White.copy(alpha = 0.14f))
                    ),
                    shape = CircleShape
                )
                .padding(
                    start = 14.dp,
                    end = if (isZoomed) 6.dp else 14.dp,
                    top = 6.dp,
                    bottom = 6.dp
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showZoomedToFillBadge) {
                Text(
                    text = "Zoomed to fill",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
            if (isZoomed) {
                if (showZoomedToFillBadge) {
                    Text(
                        text = "•",
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 12.sp
                    )
                }
                Text(
                    text = zoomLabel,
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Text(
                    text = "•",
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 12.sp
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable(onClick = onResetClick)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoPlayerUpNextCard(
    visible: Boolean,
    countdownSec: Int,
    upcomingFilename: String,
    onCancel: () -> Unit,
    onPlayNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.94f, animationSpec = tween(180)),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.94f, animationSpec = tween(180)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .width(300.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xEE0E0E12))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.36f), Color.White.copy(alpha = 0.12f))
                    ),
                    shape = RoundedCornerShape(22.dp)
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Up next in ${countdownSec}s",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = Color.White.copy(alpha = 0.72f),
                    fontWeight = FontWeight.SemiBold
                )
            )
            Text(
                text = upcomingFilename,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(Color(0xFF1A1B21))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        .clickable(onClick = onCancel)
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(onClick = onPlayNow)
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Play Now",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.VideoPlayerTransientStudyAndResumePills(
    isCurrentlySkippingSilence: Boolean,
    isInPip: Boolean,
    isScrubbing: Boolean,
    controlsVisible: Boolean,
    isLocked: Boolean,
    sharpFrameToast: SharpFrameCaptureResult?,
    resumedFromToastMs: Long?,
    onDismissSharpFrame: () -> Unit,
    onStartOver: () -> Unit
) {
    AnimatedVisibility(
        visible = isCurrentlySkippingSilence && !isInPip && !isScrubbing,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(150)),
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(top = 64.dp)
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xE60B0D14))
                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.65f), CircleShape)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.FastForward,
                contentDescription = null,
                tint = Color(0xFF7DD3FC),
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "2.5x Skipping Silence",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            )
        }
    }

    AnimatedVisibility(
        visible = sharpFrameToast != null && !isInPip,
        enter = fadeIn(tween(180)) + slideInVertically(initialOffsetY = { it / 3 }),
        exit = fadeOut(tween(180)) + slideOutVertically(targetOffsetY = { it / 3 }),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(horizontal = 16.dp, vertical = 96.dp)
    ) {
        sharpFrameToast?.let { captured ->
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xEB0E1016))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(18.dp))
                    .clickable(onClick = onDismissSharpFrame)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    bitmap = captured.previewBitmap.asImageBitmap(),
                    contentDescription = "Saved sharp frame",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                )
                Column {
                    Text(
                        text = "Sharp Frame Saved",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Text(
                        text = "Pictures/Glimpse_Frames • ${FineScrubMath.formatPreciseTimestampMs(captured.timestampMs)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color(0xFF6EE7B7),
                            fontSize = 11.sp
                        )
                    )
                }
            }
        }
    }

    AnimatedVisibility(
        visible = resumedFromToastMs != null && !isInPip && !isScrubbing,
        enter = fadeIn(tween(180)) + slideInVertically(initialOffsetY = { it / 2 }),
        exit = fadeOut(tween(220)) + slideOutVertically(targetOffsetY = { it / 2 }),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = if (controlsVisible && !isLocked) 104.dp else 44.dp)
    ) {
        val resumedMs = resumedFromToastMs ?: 0L
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xE0111116))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.14f))
                    ),
                    shape = CircleShape
                )
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Replay,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.88f),
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "Resumed from ${VideoMediaItem.formatDuration(resumedMs)}",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                    .clickable(onClick = onStartOver)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "Start over",
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoPlayerSpeedDialog(
    playbackSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Playback Speed", color = Color.White, fontWeight = FontWeight.SemiBold) },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UniversalPlayerFactory.PLAYBACK_SPEEDS.forEach { spd ->
                    val selected = playbackSpeed == spd
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color(0xFF1A1A20))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .clickable { onSelectSpeed(spd) }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "${spd}x",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = if (selected) Color.Black else Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color.White)
            }
        },
        shape = RoundedCornerShape(AppRadii.cardLarge),
        containerColor = Color(0xF00E0E12)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoPlayerAspectDialog(
    aspectOption: VideoAspectOption,
    onSelectAspect: (VideoAspectOption) -> Unit,
    onDismiss: () -> Unit
) {
    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Aspect Ratio & Scaling", color = Color.White, fontWeight = FontWeight.SemiBold) },
        text = {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoAspectOption.entries.forEach { opt ->
                    val selected = aspectOption == opt
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color(0xFF1A1A20))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .clickable { onSelectAspect(opt) }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = opt.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = if (selected) Color.Black else Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color.White)
            }
        },
        shape = RoundedCornerShape(AppRadii.cardLarge),
        containerColor = Color(0xF00E0E12)
    )
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.SingleAiCaptionOverlay(
    visibleCue: String,
    subtitleSizeSp: Float,
    bottomOffset: androidx.compose.ui.unit.Dp
) {
    Box(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(start = 22.dp, end = 22.dp, bottom = bottomOffset)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xB8000000))
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = visibleCue,
            style = MaterialTheme.typography.bodyMedium.copy(
                color = Color.White,
                fontSize = subtitleSizeSp.sp,
                lineHeight = (subtitleSizeSp * 1.28f).sp,
                fontWeight = FontWeight.Medium
            ),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
private fun VideoPlayerTopHudBar(
    activeTitle: String,
    activeSeriesEpisode: SeriesEpisodeItem?,
    badgeSummary: String,
    selectedQuality: VideoQualityOption,
    sleepTimerMode: SleepTimerMode,
    sleepRemainingSeconds: Int,
    canRenameVideo: Boolean,
    showSafeViewHeaderIcon: Boolean,
    isAudioOnlyMode: Boolean,
    canPip: Boolean,
    onBack: () -> Unit,
    onRenameClick: () -> Unit,
    onQualityClick: () -> Unit,
    onOpenEpisodes: () -> Unit,
    onSleepBadgeClick: () -> Unit,
    onSafeViewLockClick: () -> Unit,
    onLockControlsClick: () -> Unit,
    onToggleAudioOnly: () -> Unit,
    onEnterPip: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PlayerGlassCircleButton(
            icon = AppIcons.ArrowBack,
            size = 38.dp,
            onClick = onBack
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            val topBarContext = LocalContext.current
            val extPackManager = remember(topBarContext) { ExtensionPackManager.getInstance(topBarContext) }
            val extPacks by extPackManager.packs.collectAsState()
            var extensionTitle by remember(activeTitle, extPacks) { mutableStateOf<String?>(null) }
            LaunchedEffect(activeTitle, extPacks) {
                extensionTitle = VideoTitleExtensionService.resolveTitle(
                    context = topBarContext,
                    mediaUri = activeTitle,
                    fileName = activeTitle
                )
            }
            Text(
                text = extensionTitle ?: activeSeriesEpisode?.episodeTitle ?: activeTitle,
                style = MaterialTheme.typography.titleSmall.copy(
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = canRenameVideo || activeSeriesEpisode != null) {
                        if (activeSeriesEpisode != null) onOpenEpisodes() else onRenameClick()
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (badgeSummary.isNotBlank()) {
                    Text(
                        text = badgeSummary,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White.copy(alpha = 0.74f),
                            fontSize = 10.5.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
                val isManualQuality = selectedQuality != VideoQualityOption.AUTO
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isManualQuality) Color.White else Color(0x9E111116))
                        .border(
                            1.dp,
                            if (isManualQuality) Color.White else Color.White.copy(alpha = 0.24f),
                            CircleShape
                        )
                        .clickable(onClick = onQualityClick)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(if (isManualQuality) Color(0xFF0284C7) else Color(0xFF10B981))
                    )
                    Text(
                        text = selectedQuality.pillLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isManualQuality) Color.Black else Color.White
                        )
                    )
                }
                if (sleepTimerMode != SleepTimerMode.OFF) {
                    val badgeLabel = if (sleepTimerMode == SleepTimerMode.MINUTES) {
                        UniversalPlayerFactory.formatSleepCountdown(sleepRemainingSeconds)
                    } else {
                        "End"
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color(0xD914161D))
                            .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.55f), CircleShape)
                            .clickable(onClick = onSleepBadgeClick)
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(Icons.Outlined.Bedtime, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(10.dp))
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = Color.White,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                    }
                }
            }
        }

        if (showSafeViewHeaderIcon) {
            com.example.photo.ui.screens.viewer.SafeViewLockHeaderButton(
                isDark = true,
                onClick = onSafeViewLockClick
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (activeSeriesEpisode != null) {
                PlayerUtilityPill(
                    icon = Icons.Outlined.VideoLibrary,
                    label = "Episodes",
                    highlighted = false,
                    onClick = onOpenEpisodes,
                    compact = true
                )
            }

            PlayerGlassCircleButton(
                icon = if (isAudioOnlyMode) Icons.Outlined.Videocam else Icons.Outlined.Headphones,
                size = 36.dp,
                iconSize = 17.dp,
                onClick = onToggleAudioOnly
            )

            if (canPip) {
                PlayerGlassCircleButton(
                    icon = Icons.Outlined.PictureInPictureAlt,
                    size = 36.dp,
                    iconSize = 17.dp,
                    onClick = onEnterPip
                )
            }

            PlayerGlassCircleButton(
                icon = Icons.Outlined.Lock,
                size = 36.dp,
                iconSize = 17.dp,
                onClick = onLockControlsClick
            )

            PlayerGlassCircleButton(
                icon = Icons.Outlined.MoreVert,
                size = 36.dp,
                iconSize = 18.dp,
                onClick = onMoreClick
            )
        }
    }
}

@Composable
private fun VideoPlayerCenterTransportDock(
    isAudioOnlyMode: Boolean,
    isOnTheGoMode: Boolean,
    isSafeViewLocked: Boolean,
    hasPreviousVideo: Boolean,
    hasNextVideo: Boolean,
    positionMs: Long,
    isEnded: Boolean,
    isPlaying: Boolean,
    boostedVolumeFraction: Float,
    onPrevious: () -> Unit,
    onRewind15: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onForward15: () -> Unit,
    onNext: () -> Unit,
    onStepVolume: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!isAudioOnlyMode && !isOnTheGoMode) {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            PlayerGlassCircleButton(
                icon = Icons.Outlined.SkipPrevious,
                size = 44.dp,
                iconSize = 24.dp,
                enabled = !isSafeViewLocked && (hasPreviousVideo || positionMs > 0L),
                onClick = onPrevious
            )
            SkipFifteenGlassButton(
                isForward = false,
                onClick = onRewind15
            )
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(Color(0xB8111116))
                    .border(1.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = when {
                        isEnded -> Icons.Outlined.Replay
                        isPlaying -> Icons.Outlined.Pause
                        else -> Icons.Outlined.PlayArrow
                    },
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "play_pause_morph"
                ) { iconVec ->
                    Icon(
                        imageVector = iconVec,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            SkipFifteenGlassButton(
                isForward = true,
                onClick = onForward15
            )
            PlayerGlassCircleButton(
                icon = Icons.Outlined.SkipNext,
                size = 44.dp,
                iconSize = 24.dp,
                enabled = !isSafeViewLocked && hasNextVideo,
                onClick = onNext
            )
        }
    } else {
        Column(
            modifier = modifier
                .navigationBarsPadding()
                .padding(bottom = if (isOnTheGoMode && !isAudioOnlyMode) 176.dp else 128.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(32.dp))
                    .background(if (isOnTheGoMode && !isAudioOnlyMode) Color(0xCC0D0E12) else Color.Transparent)
                    .then(
                        if (isOnTheGoMode && !isAudioOnlyMode) {
                            Modifier
                                .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(32.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        } else {
                            Modifier
                        }
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isOnTheGoMode) 10.dp else 16.dp)
            ) {
                PlayerGlassCircleButton(
                    icon = Icons.Outlined.SkipPrevious,
                    size = if (isOnTheGoMode) 50.dp else 44.dp,
                    iconSize = 24.dp,
                    enabled = hasPreviousVideo || positionMs > 0L,
                    onClick = onPrevious
                )
                SkipFifteenGlassButton(
                    isForward = false,
                    onClick = onRewind15
                )
                PlayerGlassCircleButton(
                    icon = if (isEnded) Icons.Outlined.Replay else if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                    size = if (isOnTheGoMode) 58.dp else 64.dp,
                    iconSize = 30.dp,
                    onClick = onTogglePlayPause
                )
                SkipFifteenGlassButton(
                    isForward = true,
                    onClick = onForward15
                )
                PlayerGlassCircleButton(
                    icon = Icons.Outlined.SkipNext,
                    size = if (isOnTheGoMode) 50.dp else 44.dp,
                    iconSize = 24.dp,
                    enabled = hasNextVideo,
                    onClick = onNext
                )
            }

            if (isOnTheGoMode && !isAudioOnlyMode) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xC80D0E12))
                        .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "-Vol",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onStepVolume(-0.10f) }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                    Text(
                        text = "${(boostedVolumeFraction * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (boostedVolumeFraction > 1.0f) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.72f),
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Text(
                        text = "+Vol",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        ),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onStepVolume(0.10f) }
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.VideoPlayerBottomPlaybackAndSwipeRow(
    isLandscape: Boolean,
    playbackSpeed: Float,
    aspectOption: VideoAspectOption,
    tracksHighlighted: Boolean,
    subActive: Boolean,
    loopActive: Boolean,
    sleepActive: Boolean,
    moreActive: Boolean,
    hasMoreVideos: Boolean,
    onOpenSpeed: () -> Unit,
    onCycleAspect: () -> Unit,
    onToggleCaptionsQuick: () -> Unit,
    onOpenTracks: () -> Unit,
    onCycleLoopQuick: () -> Unit,
    onOpenSleep: () -> Unit,
    onOpenMore: () -> Unit,
    onOpenMoreVideos: () -> Unit
) {
    if (isLandscape) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerUtilityPill(
                    icon = Icons.Outlined.Speed,
                    label = "${playbackSpeed}x",
                    highlighted = playbackSpeed != 1.0f,
                    onClick = onOpenSpeed,
                    isLandscapeWrapPill = true
                )
                PlayerUtilityPill(
                    icon = Icons.Outlined.AspectRatio,
                    label = aspectOption.label,
                    highlighted = aspectOption != VideoAspectOption.FIT,
                    onClick = onCycleAspect,
                    isLandscapeWrapPill = true
                )
                PlayerUtilityPill(
                    icon = Icons.Outlined.ClosedCaption,
                    label = "CC",
                    highlighted = subActive,
                    showUnderline = subActive,
                    onClick = onToggleCaptionsQuick,
                    isLandscapeWrapPill = true
                )
                PlayerUtilityPill(
                    icon = Icons.Outlined.Audiotrack,
                    label = "Tracks",
                    highlighted = tracksHighlighted,
                    onClick = onOpenTracks,
                    isLandscapeWrapPill = true
                )
                PlayerUtilityPill(
                    icon = Icons.Outlined.Repeat,
                    label = "Loop",
                    highlighted = loopActive,
                    onClick = onCycleLoopQuick,
                    isLandscapeWrapPill = true
                )
                PlayerUtilityPill(
                    icon = Icons.Outlined.Bedtime,
                    label = "Sleep",
                    highlighted = sleepActive,
                    onClick = onOpenSleep,
                    isLandscapeWrapPill = true
                )
                PlayerUtilityPill(
                    icon = Icons.Outlined.MoreVert,
                    label = "More",
                    highlighted = moreActive,
                    onClick = onOpenMore,
                    isLandscapeWrapPill = true
                )
            }
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlayerUtilityPill(
                icon = Icons.Outlined.Speed,
                label = "${playbackSpeed}x",
                highlighted = playbackSpeed != 1.0f,
                onClick = onOpenSpeed,
                modifier = Modifier.weight(1f),
                centered = true,
                compact = true
            )
            PlayerUtilityPill(
                icon = Icons.Outlined.AspectRatio,
                label = aspectOption.label,
                highlighted = aspectOption != VideoAspectOption.FIT,
                onClick = onCycleAspect,
                modifier = Modifier.weight(1f),
                centered = true,
                compact = true
            )
            PlayerUtilityPill(
                icon = Icons.Outlined.ClosedCaption,
                label = "Audio/CC",
                highlighted = tracksHighlighted,
                showUnderline = subActive,
                onClick = onOpenTracks,
                modifier = Modifier.weight(1f),
                centered = true,
                compact = true
            )
            PlayerUtilityPill(
                icon = Icons.Outlined.MoreVert,
                label = "More",
                highlighted = moreActive,
                onClick = onOpenMore,
                modifier = Modifier.weight(1f),
                centered = true,
                compact = true
            )
        }
    }

    if (hasMoreVideos && !isLandscape) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clip(CircleShape)
                .clickable(onClick = onOpenMoreVideos)
                .padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowUp,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.68f),
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "Swipe up for more videos",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium
                )
            )
        }
    }
}

@Composable
private fun VideoPlayerGestureOverlayBox(
    ui: VideoPlayerChromeState,
    playlistCount: Int,
    fillScale: Float,
    exoPlayer: ExoPlayer,
    audioManager: AudioManager?,
    activity: Activity?,
    context: Context,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    durationMs: Long,
    getLatestDurationMs: () -> Long,
    onUpdatePositionMs: (Long) -> Unit,
    onDoubleTapSeek: (Long) -> Unit,
    onTogglePlayPause: () -> Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (ui.isInPip) {
                    Modifier
                } else {
                    Modifier
                        .pointerInput(ui.isLocked, ui.isAudioOnlyMode, fillScale, ui.viewportSize) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    if (ui.isLocked || ui.isInPip || ui.isAudioOnlyMode) return@awaitEachGesture
                    awaitFirstDown(requireUnconsumed = false)
                    var totalSingleFingerPanX = 0f
                    var totalSingleFingerPanY = 0f
                    var singleFingerPanLocked = false

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (ui.isLocked || ui.isInPip || ui.isAudioOnlyMode) {
                                break
                            }
                            val pressed = event.changes.count { change -> change.pressed }
                            val currentZoom = ui.zoomScale
                            if (pressed >= 2) {
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()
                                val step = UniversalPlayerFactory.applyPinchZoomStep(
                                    previousVirtualScale = ui.virtualZoomScale,
                                    previousDisplayScale = currentZoom,
                                    zoomChange = zoomChange,
                                    fillScale = fillScale
                                )
                                val nextVirtual = step.virtualScale.coerceIn(ZoomableVideoMath.MIN_ZOOM, ZoomableVideoMath.MAX_ZOOM)
                                val nextDisplay = minOf(ZoomableVideoMath.MAX_ZOOM, step.snappedDisplayScale)
                                ui.virtualZoomScale = nextVirtual
                                ui.zoomScale = nextDisplay
                                ui.panX = if (nextDisplay > 1.01f) {
                                    UniversalPlayerFactory.clampVideoPan(
                                        offsetPx = ui.panX + panChange.x,
                                        viewportSpanPx = ui.viewportSize.width.toFloat(),
                                        scale = nextDisplay
                                    )
                                } else 0f
                                ui.panY = if (nextDisplay > 1.01f) {
                                    UniversalPlayerFactory.clampVideoPan(
                                        offsetPx = ui.panY + panChange.y,
                                        viewportSpanPx = ui.viewportSize.height.toFloat(),
                                        scale = nextDisplay
                                    )
                                } else 0f
                                ui.isPinchingOrDragging = true
                                if (step.enteredFillSnapZone) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    ui.showZoomedToFillBadge = true
                                    ui.zoomFillBadgeToken += 1
                                }
                                event.changes.forEach { change -> change.consume() }
                            } else if (pressed == 1 && currentZoom > 1.01f) {
                                val panChange = event.calculatePan()
                                totalSingleFingerPanX += panChange.x
                                totalSingleFingerPanY += panChange.y
                                if (!singleFingerPanLocked &&
                                    hypot(totalSingleFingerPanX, totalSingleFingerPanY) > touchSlop
                                ) {
                                    singleFingerPanLocked = true
                                }
                                if (singleFingerPanLocked) {
                                    ui.panX = UniversalPlayerFactory.clampVideoPan(
                                        offsetPx = ui.panX + panChange.x,
                                        viewportSpanPx = ui.viewportSize.width.toFloat(),
                                        scale = currentZoom
                                    )
                                    ui.panY = UniversalPlayerFactory.clampVideoPan(
                                        offsetPx = ui.panY + panChange.y,
                                        viewportSpanPx = ui.viewportSize.height.toFloat(),
                                        scale = currentZoom
                                    )
                                    ui.isPinchingOrDragging = true
                                    event.changes.forEach { change -> change.consume() }
                                }
                            }
                            if (pressed == 0) {
                                break
                            }
                        }
                    } finally {
                        ui.isPinchingOrDragging = false
                        if (ui.zoomScale < UniversalPlayerFactory.ZOOM_RESET_SNAP_THRESHOLD) {
                            ui.resetZoomTransform()
                        }
                    }
                }
            }
            .pointerInput(ui.isLocked, ui.isSafeViewLocked, ui.isInPip, ui.isAudioOnlyMode, audioManager, ui.isLandscape, playlistCount, ui.showMoreVideosOverlay) {
                val verticalSlopPx = 16.dp.toPx()
                val bottomEdgeHandlePx = 56.dp.toPx()
                val drawerSwipeThresholdPx = 48.dp.toPx()
                awaitEachGesture {
                    if (ui.isLocked || ui.isSafeViewLocked || ui.isInPip || ui.isAudioOnlyMode || ui.showMoreVideosOverlay || ui.zoomScale > 1.01f) {
                        return@awaitEachGesture
                    }
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val hasMoreVideos = playlistCount > 1
                    val zone = UniversalPlayerFactory.resolveThreeZoneVerticalGesture(
                        startX = down.position.x,
                        startY = down.position.y,
                        viewportWidthPx = w,
                        viewportHeightPx = h,
                        bottomEdgeHandlePx = bottomEdgeHandlePx,
                        hasMoreVideos = hasMoreVideos
                    )

                    var brightAccum = UniversalPlayerFactory.readEffectiveBrightnessFraction(
                        context = context,
                        activity = activity
                    )

                    val maxVol = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
                    var volNormAccum = run {
                        val curVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                        val boostedFrac = ui.boostedVolumeFraction
                        if (curVol >= maxVol && boostedFrac > 1.0f) {
                            boostedFrac.coerceIn(1f, UniversalPlayerFactory.MAX_BOOSTED_VOLUME_FRACTION)
                        } else {
                            (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
                        }
                    }
                    var lastAppliedVolStep = UniversalPlayerFactory.normalizedVolumeToStreamStep(volNormAccum.coerceAtMost(1f), maxVol)

                    var totalDx = 0f
                    var totalDy = 0f
                    var verticalLocked = false

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            if (ui.isLocked || ui.isSafeViewLocked || ui.isInPip || ui.isAudioOnlyMode || ui.showMoreVideosOverlay || ui.zoomScale > 1.01f || pressed >= 2) {
                                break
                            }
                            if (pressed == 0) {
                                break
                            }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.first()
                        val delta = change.positionChange()
                        if (!verticalLocked) {
                            totalDx += delta.x
                            totalDy += delta.y
                            val absDx = abs(totalDx)
                            val absDy = abs(totalDy)
                            if (absDx >= verticalSlopPx && absDx >= absDy) {
                                break
                            }
                            if (zone == PlayerVerticalGestureZone.CENTER_OR_BOTTOM_DRAWER) {
                                if (hasMoreVideos && totalDy <= -drawerSwipeThresholdPx && absDy > absDx * 1.15f) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    ui.showMoreVideosOverlay = true
                                    ui.controlsVisible = false
                                    change.consume()
                                    break
                                }
                            } else if (absDy >= verticalSlopPx) {
                                if (UniversalPlayerFactory.isPredominantlyVerticalDrag(totalDx, totalDy, verticalSlopPx)) {
                                    verticalLocked = true
                                    ui.isDraggingHud = true
                                    ui.isPlayerHudVisible = true
                                    change.consume()
                                } else {
                                    break
                                }
                            }
                        }
                        if (verticalLocked && delta.y != 0f) {
                            change.consume()
                            if (zone == PlayerVerticalGestureZone.LEFT_BRIGHTNESS) {
                                brightAccum = UniversalPlayerFactory.applyWindowBrightnessFraction(
                                    activity = activity,
                                    fraction = UniversalPlayerFactory.mapVerticalDragToUnitFraction(
                                        currentFraction = brightAccum,
                                        dyPx = delta.y,
                                        viewportHeightPx = h,
                                        minVal = UniversalPlayerFactory.BRIGHTNESS_MIN,
                                        maxVal = UniversalPlayerFactory.BRIGHTNESS_MAX
                                    )
                                )
                                ui.playerHudState = PlayerBrightnessVolumeHudState(
                                    kind = PlayerBrightnessVolumeKind.BRIGHTNESS,
                                    levelFraction = brightAccum
                                )
                                ui.isPlayerHudVisible = true
                            } else if (zone == PlayerVerticalGestureZone.RIGHT_VOLUME) {
                                val am = audioManager ?: continue
                                volNormAccum = UniversalPlayerFactory.mapVerticalDragToUnitFraction(
                                    currentFraction = volNormAccum,
                                    dyPx = delta.y,
                                    viewportHeightPx = h,
                                    minVal = 0f,
                                    maxVal = UniversalPlayerFactory.MAX_BOOSTED_VOLUME_FRACTION
                                )
                                val systemFrac = volNormAccum.coerceAtMost(1f)
                                val nextStep = UniversalPlayerFactory.normalizedVolumeToStreamStep(systemFrac, maxVol)
                                if (nextStep != lastAppliedVolStep) {
                                    am.setStreamVolume(AudioManager.STREAM_MUSIC, nextStep, 0)
                                    lastAppliedVolStep = nextStep
                                }
                                ui.boostedVolumeFraction = volNormAccum
                                ui.playerHudState = PlayerBrightnessVolumeHudState(
                                    kind = PlayerBrightnessVolumeKind.VOLUME,
                                    levelFraction = volNormAccum
                                )
                                ui.isPlayerHudVisible = true
                            }
                        }
                    }
                                            } finally {
                                                if (verticalLocked) {
                                                    ui.isDraggingHud = false
                                                    ui.hudReleaseToken += 1
                                                }
                                            }
                                        }
                                    }
                                    .pointerInput(ui.isLocked, ui.isSafeViewLocked, ui.isAudioOnlyMode, ui.showMoreVideosOverlay) {
                                        if (ui.isLocked || ui.isSafeViewLocked || ui.isAudioOnlyMode || ui.showMoreVideosOverlay) return@pointerInput
                val touchSlopPx = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val anchorY = down.position.y
                    var lastX = down.position.x
                    var accumDx = 0f
                    var accumDy = 0f
                    var horizontalScrubLocked = false
                    var scrubPos = exoPlayer.currentPosition.coerceAtLeast(0L)

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                if (horizontalScrubLocked) {
                                    exoPlayer.seekTo(scrubPos)
                                    onUpdatePositionMs(scrubPos)
                                }
                                break
                            }
                            if (change.isConsumed && !horizontalScrubLocked) {
                                break
                            }
                            val dx = change.position.x - lastX
                            val dy = change.position.y - anchorY
                            accumDx += dx
                            accumDy = dy
                            lastX = change.position.x

                            if (!horizontalScrubLocked) {
                                if (abs(accumDx) > touchSlopPx && abs(accumDx) > abs(accumDy) * 1.25f) {
                                    horizontalScrubLocked = true
                                    ui.isScrubbing = true
                                    ui.isFineScrubbing = false
                                    ui.scrubPreviewMs = scrubPos
                                    change.consume()
                                }
                            } else {
                                change.consume()
                                val upwardDp = (anchorY - change.position.y).toDp().value
                                val fineMode = FineScrubMath.isFineModeTriggered(upwardDp)
                                val activeDur = getLatestDurationMs().coerceAtLeast(1L)
                                val deltaMs = FineScrubMath.computeScrubDeltaMs(
                                    dxPx = dx,
                                    canvasWidthPx = size.width.toFloat().coerceAtLeast(1f),
                                    durationMs = activeDur,
                                    isFineMode = fineMode
                                )
                                scrubPos = (scrubPos + deltaMs).coerceIn(0L, activeDur)
                                ui.scrubPreviewMs = scrubPos
                                ui.isFineScrubbing = fineMode
                                ui.scrubThumbCenterX = (scrubPos.toFloat() / activeDur.toFloat()) * ui.bottomControlsWidthPx
                            }
                        }
                    } finally {
                        if (horizontalScrubLocked) {
                            ui.isScrubbing = false
                            ui.isFineScrubbing = false
                        }
                    }
                }
            }
            .pointerInput(ui.isLocked, ui.isSafeViewLocked) {
                detectTapGestures(
                    onTap = {
                        if (ui.isSafeViewLocked) {
                            ui.safeViewRevealToken += 1
                            ui.markPlayerInteraction()
                        } else if (ui.isLocked) {
                            ui.showUnlockPill = true
                            ui.unlockPillToken += 1
                        } else if (ui.isIdlePauseOverlayVisible) {
                            ui.isIdlePauseOverlayVisible = false
                            ui.controlsVisible = true
                            ui.controlsResetToken += 1
                            ui.markPlayerInteraction()
                        } else {
                            ui.controlsVisible = !ui.controlsVisible
                            if (!ui.controlsVisible) {
                                ui.isIntroMetadataVisible = false
                            }
                            ui.controlsResetToken += 1
                            ui.markPlayerInteraction()
                        }
                    },
                    onDoubleTap = { tapOffset ->
                        if (!ui.isLocked && !ui.isSafeViewLocked) {
                            ui.markPlayerInteraction()
                            ui.controlsResetToken += 1
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            when (UniversalPlayerFactory.resolveDoubleTapZone(tapOffset.x, width)) {
                                DoubleTapZone.LEFT_REWIND -> onDoubleTapSeek(-UniversalPlayerFactory.DOUBLE_TAP_SEEK_MS)
                                DoubleTapZone.RIGHT_FORWARD -> onDoubleTapSeek(UniversalPlayerFactory.DOUBLE_TAP_SEEK_MS)
                                DoubleTapZone.CENTER_TOGGLE_PLAY_PAUSE -> {
                                    val nowPlaying = onTogglePlayPause()
                                    ui.seekIndicatorText = if (nowPlaying) "Play" else "Pause"
                                    ui.seekIndicatorToken += 1
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        }
                    },
                    onLongPress = {
                        if (!ui.isLocked && !ui.isSafeViewLocked) {
                            ui.speedBeforeBoost = ui.playbackSpeed
                            ui.isLongPressBoosted = true
                            exoPlayer.setPlaybackSpeed(2.0f)
                        }
                    },
                    onPress = {
                        try {
                            tryAwaitRelease()
                        } finally {
                            if (ui.isLongPressBoosted) {
                                ui.isLongPressBoosted = false
                                exoPlayer.setPlaybackSpeed(ui.speedBeforeBoost)
                            }
                        }
                    }
                )
            }
                }
            )
    )
}

@Composable
private fun VideoPlayerRowAAndSeekbar(
    isSafeViewLocked: Boolean,
    isFavorite: Boolean,
    isSaved: Boolean,
    canEdit: Boolean,
    isOrientationLocked: Boolean,
    isLandscape: Boolean,
    hasMoreVideos: Boolean,
    shownPos: Long,
    durationMs: Long,
    effectiveDuration: Long,
    rightLabel: String,
    activeSeriesEpisode: SeriesEpisodeItem?,
    videoChapters: List<VideoChapter>,
    activeChapter: VideoChapter?,
    loopingChapterIndex: Int?,
    isScrubbing: Boolean,
    scrubPreviewMs: Long,
    abLoopRange: AbLoopRange,
    videoBookmarks: List<VideoBookmarkEntity>,
    onToggleFavorite: () -> Unit,
    onToggleSaved: () -> Unit,
    onEditClick: () -> Unit,
    onShareClick: () -> Unit,
    onToggleOrientationLock: () -> Unit,
    onToggleLandscapePortrait: () -> Unit,
    onToggleRemainingTime: () -> Unit,
    onOpenEpisodes: () -> Unit,
    onOpenChapters: () -> Unit,
    onOpenMoreVideos: () -> Unit,
    keyframeIndexProvider: (Long) -> Int,
    onScrubStart: (Long, Float) -> Unit,
    onScrubChange: (Long, Float, Boolean) -> Unit,
    onScrubFinish: (Long) -> Unit,
    onBookmarkClick: (VideoBookmarkEntity) -> Unit,
    onControlsWidthChanged: (Float) -> Unit,
    onSeekBarOffsetXChanged: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isSafeViewLocked) Arrangement.End else Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!isSafeViewLocked) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 8.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlayerGlassActionCirclePill(
                    icon = if (isFavorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = if (isFavorite) "Unlike" else "Like",
                    highlighted = isFavorite,
                    activeTint = Color(0xFFFB7185),
                    onClick = onToggleFavorite
                )
                PlayerGlassActionCirclePill(
                    icon = if (isSaved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (isSaved) "Unsave" else "Save",
                    highlighted = isSaved,
                    activeTint = Color(0xFF60A5FA),
                    onClick = onToggleSaved
                )
                if (canEdit) {
                    if (isLandscape) {
                        PlayerUtilityPill(
                            icon = Icons.Outlined.Tune,
                            label = "Edit",
                            highlighted = false,
                            onClick = onEditClick
                        )
                    } else {
                        PlayerGlassActionCirclePill(
                            icon = Icons.Outlined.Tune,
                            contentDescription = "Edit video",
                            highlighted = false,
                            onClick = onEditClick
                        )
                    }
                }
                PlayerGlassActionCirclePill(
                    icon = Icons.Outlined.Share,
                    contentDescription = "Share",
                    highlighted = false,
                    onClick = onShareClick
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 8.dp else 6.dp)
        ) {
            if (isLandscape && hasMoreVideos) {
                PlayerUtilityPill(
                    icon = Icons.Outlined.KeyboardArrowUp,
                    label = "More videos",
                    highlighted = false,
                    onClick = onOpenMoreVideos,
                    isLandscapeWrapPill = true
                )
            }
            PlayerGlassActionCirclePill(
                icon = Icons.Outlined.ScreenLockRotation,
                contentDescription = if (isOrientationLocked) "Unlock Orientation" else "Lock Orientation",
                highlighted = isOrientationLocked,
                activeTint = Color(0xFF38BDF8),
                onClick = onToggleOrientationLock
            )
            PlayerUtilityPill(
                icon = Icons.Outlined.ScreenRotation,
                label = if (isLandscape) "Portrait" else "Landscape",
                highlighted = isLandscape,
                onClick = onToggleLandscapePortrait,
                compact = !isLandscape
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .clickable(onClick = onToggleLandscapePortrait),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isLandscape) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen,
                    contentDescription = if (isLandscape) "Exit Fullscreen" else "Fullscreen",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    if (activeSeriesEpisode != null) {
        Text(
            text = "Season ${activeSeriesEpisode.seasonNumber} Episode ${activeSeriesEpisode.episodeNumber}",
            style = MaterialTheme.typography.labelMedium.copy(
                color = Color.White.copy(alpha = 0.88f),
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.5.sp
            ),
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onOpenEpisodes)
                .padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }

    if (videoChapters.isNotEmpty() && activeChapter != null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { onControlsWidthChanged(it.width.toFloat().coerceAtLeast(1f)) },
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "${VideoMediaItem.formatDuration(shownPos)} / $rightLabel",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = Modifier
                        .clickable(onClick = onToggleRemainingTime)
                        .padding(vertical = 2.dp)
                )
                InlineActiveChapterPill(
                    chapterTitle = activeChapter.title,
                    isLoopingChapter = loopingChapterIndex == activeChapter.index,
                    onClick = onOpenChapters,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            ChapterSegmentedSeekBar(
                positionMs = shownPos,
                durationMs = effectiveDuration,
                chapters = videoChapters,
                isScrubbing = isScrubbing,
                scrubPositionMs = scrubPreviewMs,
                keyframeIndexProvider = keyframeIndexProvider,
                onScrubStart = { initPos, thumbX, _ -> onScrubStart(initPos, thumbX) },
                onScrubChange = onScrubChange,
                onScrubFinish = onScrubFinish,
                abLoopRange = abLoopRange,
                bookmarks = videoBookmarks,
                onBookmarkClick = onBookmarkClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        onSeekBarOffsetXChanged(coords.positionInParent().x)
                    }
            )
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { onControlsWidthChanged(it.width.toFloat().coerceAtLeast(1f)) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = VideoMediaItem.formatDuration(shownPos),
                style = MaterialTheme.typography.labelSmall.copy(color = Color.White),
                modifier = Modifier.width(54.dp)
            )
            ChapterSegmentedSeekBar(
                positionMs = shownPos,
                durationMs = effectiveDuration,
                chapters = emptyList(),
                isScrubbing = isScrubbing,
                scrubPositionMs = scrubPreviewMs,
                keyframeIndexProvider = keyframeIndexProvider,
                onScrubStart = { initPos, thumbX, _ -> onScrubStart(initPos, thumbX) },
                onScrubChange = onScrubChange,
                onScrubFinish = onScrubFinish,
                abLoopRange = abLoopRange,
                bookmarks = videoBookmarks,
                onBookmarkClick = onBookmarkClick,
                modifier = Modifier
                    .weight(1f)
                    .onGloballyPositioned { coords ->
                        onSeekBarOffsetXChanged(coords.positionInParent().x)
                    }
            )
            Text(
                text = rightLabel,
                style = MaterialTheme.typography.labelSmall.copy(color = Color.White),
                modifier = Modifier
                    .clickable(onClick = onToggleRemainingTime)
                    .padding(horizontal = 4.dp)
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPlayerControlsHudOverlay(
    ui: VideoPlayerChromeState,
    activeTitle: String,
    activeUri: Uri,
    filePath: String,
    sizeBytes: Long,
    cloudMediaId: Long,
    currentVideo: VideoMediaItem,
    activeSeriesEpisode: SeriesEpisodeItem?,
    badgeSummary: String,
    selectedQuality: VideoQualityOption,
    canRenameVideo: Boolean,
    isPrivateVaultPlayback: Boolean,
    safeViewLockFeatureEnabled: Boolean,
    isPortraitVideo: Boolean,
    isFavorite: Boolean,
    isSaved: Boolean,
    canEdit: Boolean,
    hasPreviousVideo: Boolean,
    hasNextVideo: Boolean,
    hasMoreVideos: Boolean,
    positionMs: Long,
    durationMs: Long,
    isEnded: Boolean,
    isPlaying: Boolean,
    scrubRevision: Int,
    videoWidth: Int,
    videoHeight: Int,
    videoChapters: List<VideoChapter>,
    loopingChapterIndex: Int?,
    isAiCaptionsEnabled: Boolean,
    isAiDubbingEnabled: Boolean,
    externalSubtitleName: String?,
    audioDelayMs: Long,
    subtitleDelayMs: Long,
    abLoopRange: AbLoopRange,
    videoBookmarks: List<VideoBookmarkEntity>,
    scrubThumbnailProvider: VideoScrubThumbnailProvider,
    exoPlayer: ExoPlayer,
    audioManager: AudioManager?,
    activity: Activity?,
    context: Context,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    scope: kotlinx.coroutines.CoroutineScope,
    userPrefs: com.example.photo.data.UserPreferencesRepository,
    repository: MediaRepository,
    sensorAutoRotateController: VideoAutoRotateController,
    onBack: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSkipBy: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenEpisodes: () -> Unit,
    onEditVideoClick: ((String, String, Long, Long) -> Unit)?,
    onUpdatePositionMs: (Long) -> Unit,
    onTriggerHeartBurst: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = ui.controlsVisible && !ui.isIdlePauseOverlayVisible && !ui.isLocked && !ui.isSafeViewLocked && !ui.isInPip && !ui.showMoreVideosOverlay,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.72f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.78f)
                        )
                    )
                )
        ) {
            if (!ui.isSafeViewLocked) {
                VideoPlayerTopHudBar(
                    activeTitle = activeTitle,
                    activeSeriesEpisode = activeSeriesEpisode,
                    badgeSummary = badgeSummary,
                    selectedQuality = selectedQuality,
                    sleepTimerMode = ui.sleepTimerMode,
                    sleepRemainingSeconds = ui.sleepRemainingSeconds,
                    canRenameVideo = canRenameVideo,
                    showSafeViewHeaderIcon = com.example.photo.ui.screens.viewer.SafeViewLockPolicy.shouldShowHeaderLockIcon(safeViewLockFeatureEnabled, ui.isSafeViewLocked),
                    isAudioOnlyMode = ui.isAudioOnlyMode,
                    canPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null,
                    onBack = onBack,
                    onRenameClick = {
                        ui.controlsVisible = true
                        ui.showRenameVideoDialog = true
                    },
                    onQualityClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        ui.activeSheet = PlayerOverlaySheet.QUALITY
                    },
                    onOpenEpisodes = onOpenEpisodes,
                    onSleepBadgeClick = { ui.activeSheet = PlayerOverlaySheet.SLEEP },
                    onSafeViewLockClick = {
                        ui.controlsVisible = false
                        ui.showMoreVideosOverlay = false
                        ui.showManualRotatePrompt = false
                        ui.isSafeViewLocked = true
                        ui.safeViewRevealToken += 1
                        activity?.requestedOrientation = VideoOrientationPolicy.resolveSafeLockOrientation(
                            isCurrentlyLandscape = ui.isLandscape,
                            lastSensorOrientation = ui.lastStableSensorOrientation
                        )
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onLockControlsClick = {
                        ui.isLocked = true
                        ui.controlsVisible = false
                        ui.showUnlockPill = true
                        ui.unlockPillToken += 1
                    },
                    onToggleAudioOnly = {
                        if (ui.isAudioOnlyMode) {
                            ui.isAudioOnlyMode = false
                            VideoAudioModeController.applyAudioOnlyTrackMode(exoPlayer, false)
                            GlimpsePlaybackService.stopService(context)
                            if (isPlaying) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            VideoAudioModeController.applyAudioOnlyTrackMode(exoPlayer, true)
                            ui.isAudioOnlyMode = true
                            ui.controlsVisible = true
                            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                            if (!isPrivateVaultPlayback) {
                                val artistLabel = currentVideo.bucketName?.takeIf { it.isNotBlank() } ?: "Glimpse Video"
                                GlimpsePlaybackService.startWithPlayer(
                                    context = context,
                                    player = exoPlayer,
                                    title = activeTitle,
                                    artist = artistLabel,
                                    uriString = activeUri.toString(),
                                    durationMs = durationMs
                                )
                            }
                        }
                    },
                    onEnterPip = {
                        if (activity != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            if (ui.isAudioOnlyMode) {
                                ui.isAudioOnlyMode = false
                                VideoAudioModeController.applyAudioOnlyTrackMode(exoPlayer, false)
                                GlimpsePlaybackService.stopService(context)
                            }
                            ui.controlsVisible = false
                            ui.isPlayerHudVisible = false
                            ui.activeSheet = PlayerOverlaySheet.NONE
                            ui.showMoreVideosOverlay = false
                            ui.showManualRotatePrompt = false
                            runCatching {
                                activity.enterPictureInPictureMode(
                                    PipController.buildPipParams(
                                        context = context,
                                        videoWidth = videoWidth,
                                        videoHeight = videoHeight,
                                        isPlaying = isPlaying,
                                        sourceRectHint = ui.videoSurfaceBounds,
                                        autoEnterEnabled = !ui.isLocked && !ui.isAudioOnlyMode && isPlaying
                                    )
                                )
                            }
                        }
                    },
                    onMoreClick = { ui.activeSheet = PlayerOverlaySheet.MORE },
                    modifier = Modifier.align(Alignment.TopCenter)
                )
            }

            VideoPlayerCenterTransportDock(
                isAudioOnlyMode = ui.isAudioOnlyMode,
                isOnTheGoMode = ui.isOnTheGoMode,
                isSafeViewLocked = ui.isSafeViewLocked,
                hasPreviousVideo = hasPreviousVideo,
                hasNextVideo = hasNextVideo,
                positionMs = positionMs,
                isEnded = isEnded,
                isPlaying = isPlaying,
                boostedVolumeFraction = ui.boostedVolumeFraction,
                onPrevious = onPrevious,
                onRewind15 = { onSkipBy(-UniversalPlayerFactory.SKIP_INTERVAL_MS) },
                onTogglePlayPause = onTogglePlayPause,
                onForward15 = { onSkipBy(UniversalPlayerFactory.SKIP_INTERVAL_MS) },
                onNext = onNext,
                onStepVolume = { delta ->
                    val maxSteps = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
                    val nextFrac = (ui.boostedVolumeFraction + delta)
                        .coerceIn(0f, UniversalPlayerFactory.MAX_BOOSTED_VOLUME_FRACTION)
                    val streamStep = UniversalPlayerFactory.normalizedVolumeToStreamStep(
                        nextFrac.coerceIn(0f, 1f),
                        maxSteps
                    )
                    audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, streamStep, 0)
                    ui.boostedVolumeFraction = nextFrac
                    ui.playerHudState = PlayerBrightnessVolumeHudState(
                        kind = PlayerBrightnessVolumeKind.VOLUME,
                        levelFraction = nextFrac
                    )
                    ui.isPlayerHudVisible = true
                    ui.hudReleaseToken += 1
                },
                modifier = Modifier.align(
                    if (!ui.isAudioOnlyMode && !ui.isOnTheGoMode) Alignment.Center else Alignment.BottomCenter
                )
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val nearestPreviewFrame = remember(ui.isScrubbing, ui.scrubPreviewMs, scrubRevision, scrubThumbnailProvider) {
                    if (ui.isScrubbing) scrubThumbnailProvider.getNearestThumbnail(ui.scrubPreviewMs) else null
                }
                val effectiveDuration = durationMs.coerceAtLeast(1L)
                val shownPos = if (ui.isScrubbing) ui.scrubPreviewMs else positionMs
                val scrubbedChapter = remember(ui.isScrubbing, videoChapters, ui.scrubPreviewMs) {
                    if (ui.isScrubbing && videoChapters.isNotEmpty()) {
                        VideoChapterMath.findActiveChapter(videoChapters, ui.scrubPreviewMs)
                    } else null
                }
                FineScrubbingOverlay(
                    visible = ui.isScrubbing && !ui.isInPip,
                    isFineMode = ui.isFineScrubbing,
                    scrubPositionMs = ui.scrubPreviewMs,
                    durationMs = durationMs,
                    frameProvider = { tsMs -> scrubThumbnailProvider.getNearestThumbnail(tsMs) }
                )
                VideoScrubbingPreviewCard(
                    visible = ui.isScrubbing && !ui.isFineScrubbing,
                    scrubPositionMs = ui.scrubPreviewMs,
                    thumbnail = nearestPreviewFrame,
                    thumbCenterX = ui.seekBarOffsetInRowX + ui.scrubThumbCenterX,
                    containerWidthPx = ui.bottomControlsWidthPx,
                    isPortraitVideo = isPortraitVideo,
                    isFineScrubbing = ui.isFineScrubbing,
                    chapterTitle = scrubbedChapter?.title
                )

                val activeChapter = remember(videoChapters, shownPos) {
                    VideoChapterMath.findActiveChapter(videoChapters, shownPos)
                }
                val subActive = ui.subtitleTracks.any { it.isSelected } || isAiCaptionsEnabled
                val tracksHighlighted = subActive || isAiDubbingEnabled || externalSubtitleName != null || audioDelayMs != 0L || subtitleDelayMs != 0L
                val moreActive = ui.loopMode != VideoLoopMode.OFF || loopingChapterIndex != null || ui.sleepTimerMode != SleepTimerMode.OFF || ui.isOnTheGoMode

                val rightLabel = if (ui.showRemainingTime && durationMs > 0L) {
                    "-${VideoMediaItem.formatDuration((durationMs - shownPos).coerceAtLeast(0L))}"
                } else {
                    VideoMediaItem.formatDuration(durationMs)
                }
                VideoPlayerRowAAndSeekbar(
                    isSafeViewLocked = ui.isSafeViewLocked,
                    isFavorite = isFavorite,
                    isSaved = isSaved,
                    canEdit = canEdit,
                    isOrientationLocked = ui.isOrientationLocked,
                    isLandscape = ui.isLandscape,
                    hasMoreVideos = hasMoreVideos,
                    shownPos = shownPos,
                    durationMs = durationMs,
                    effectiveDuration = effectiveDuration,
                    rightLabel = rightLabel,
                    activeSeriesEpisode = activeSeriesEpisode,
                    videoChapters = videoChapters,
                    activeChapter = activeChapter,
                    loopingChapterIndex = loopingChapterIndex,
                    isScrubbing = ui.isScrubbing,
                    scrubPreviewMs = ui.scrubPreviewMs,
                    abLoopRange = abLoopRange,
                    videoBookmarks = videoBookmarks,
                    onToggleFavorite = {
                        val targetFavorite = !isFavorite
                        if (targetFavorite) {
                            onTriggerHeartBurst()
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        ui.showStatusToast(if (targetFavorite) "Added to Favorites" else "Removed from Favorites")
                        scope.launch {
                            val added = userPrefs.toggleFavoriteVideoUri(activeUri.toString())
                            withContext(Dispatchers.IO) {
                                runCatching { repository.syncVideoFavoriteState(currentVideo, added) }
                            }
                        }
                    },
                    onToggleSaved = {
                        scope.launch {
                            val added = userPrefs.toggleSavedVideoUri(activeUri.toString())
                            withContext(Dispatchers.IO) {
                                repository.syncVideoSavedState(currentVideo, added)
                            }
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            ui.showStatusToast(if (added) "Saved to Saved Items" else "Removed from Saved Items")
                        }
                    },
                    onEditClick = {
                        val curPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                        exoPlayer.pause()
                        onEditVideoClick?.invoke(activeUri.toString(), activeTitle, curPos, durationMs)
                    },
                    onShareClick = {
                        val shareItem = com.example.photo.model.ScreenshotItem(
                            id = if (cloudMediaId > 0L) cloudMediaId else (activeUri.toString().hashCode().toLong() and 0x7FFFFFFFL),
                            uri = activeUri,
                            filePath = filePath,
                            filename = activeTitle,
                            dateAdded = System.currentTimeMillis(),
                            dateModified = System.currentTimeMillis(),
                            sizeBytes = sizeBytes,
                            isScreenshot = false,
                            isVideo = true,
                            durationMs = durationMs
                        )
                        com.example.photo.util.ShareHelper.shareImages(context, listOf(shareItem))
                    },
                    onToggleOrientationLock = {
                        val nextLocked = !ui.isOrientationLocked
                        ui.isOrientationLocked = nextLocked
                        ui.showManualRotatePrompt = false
                        if (nextLocked) {
                            activity?.requestedOrientation = VideoOrientationPolicy.resolveSafeLockOrientation(
                                isCurrentlyLandscape = ui.isLandscape,
                                lastSensorOrientation = ui.lastStableSensorOrientation
                            )
                            ui.showStatusToast(if (ui.isLandscape) "Orientation locked (Landscape)" else "Orientation locked (Portrait)")
                        } else {
                            sensorAutoRotateController.resetLastDispatched()
                            ui.showStatusToast("Orientation unlocked")
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    onToggleLandscapePortrait = {
                        val targetLandscape = !ui.isLandscape
                        ui.showManualRotatePrompt = false
                        sensorAutoRotateController.resetLastDispatched()
                        val targetReq = if (targetLandscape) {
                            if (ui.isOrientationLocked) {
                                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            }
                        } else {
                            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        }
                        ui.resetZoomTransform()
                        ui.applyOrientation(activity, targetReq, targetLandscape)
                    },
                    onToggleRemainingTime = { ui.showRemainingTime = !ui.showRemainingTime },
                    onOpenEpisodes = onOpenEpisodes,
                    onOpenChapters = { ui.activeSheet = PlayerOverlaySheet.CHAPTERS },
                    onOpenMoreVideos = {
                        ui.showMoreVideosOverlay = true
                        ui.controlsVisible = false
                    },
                    keyframeIndexProvider = { pos -> scrubThumbnailProvider.getNearestKeyframeIndex(pos) },
                    onScrubStart = { initPos, thumbX ->
                        ui.isScrubbing = true
                        ui.isFineScrubbing = false
                        ui.scrubPreviewMs = initPos
                        ui.scrubThumbCenterX = thumbX
                    },
                    onScrubChange = { pos, thumbX, fineMode ->
                        ui.scrubPreviewMs = pos
                        ui.scrubThumbCenterX = thumbX
                        ui.isFineScrubbing = fineMode
                    },
                    onScrubFinish = { finalPos ->
                        exoPlayer.seekTo(finalPos)
                        onUpdatePositionMs(finalPos)
                        ui.isScrubbing = false
                        ui.isFineScrubbing = false
                    },
                    onBookmarkClick = { bm ->
                        exoPlayer.seekTo(bm.timestampMs)
                        onUpdatePositionMs(bm.timestampMs)
                        ui.showStatusToast("${VideoMediaItem.formatDuration(bm.timestampMs)} • ${bm.noteText}")
                    },
                    onControlsWidthChanged = { w -> ui.bottomControlsWidthPx = w },
                    onSeekBarOffsetXChanged = { x -> ui.seekBarOffsetInRowX = x }
                )

                VideoPlayerBottomPlaybackAndSwipeRow(
                    isLandscape = ui.isLandscape,
                    playbackSpeed = ui.playbackSpeed,
                    aspectOption = ui.aspectOption,
                    tracksHighlighted = tracksHighlighted,
                    subActive = subActive,
                    loopActive = ui.loopMode != VideoLoopMode.OFF,
                    sleepActive = ui.sleepTimerMode != SleepTimerMode.OFF,
                    moreActive = moreActive,
                    hasMoreVideos = hasMoreVideos,
                    onOpenSpeed = { ui.activeSheet = PlayerOverlaySheet.SPEED },
                    onCycleAspect = {
                        val next = ui.aspectOption.next()
                        ui.aspectOption = next
                        ui.resetZoomTransform()
                        ui.showStatusToast("Aspect Ratio: ${next.label}")
                    },
                    onToggleCaptionsQuick = {
                        ui.tracksFocusSection = AudioSubtitlesFocusSection.SUBTITLES
                        ui.activeSheet = PlayerOverlaySheet.TRACKS
                    },
                    onOpenTracks = {
                        ui.tracksFocusSection = AudioSubtitlesFocusSection.AUDIO
                        ui.activeSheet = PlayerOverlaySheet.TRACKS
                    },
                    onCycleLoopQuick = {
                        val next = ui.loopMode.next()
                        ui.loopMode = next
                        ui.showStatusToast(next.label)
                    },
                    onOpenSleep = { ui.activeSheet = PlayerOverlaySheet.SLEEP },
                    onOpenMore = { ui.activeSheet = PlayerOverlaySheet.MORE },
                    onOpenMoreVideos = {
                        ui.showMoreVideosOverlay = true
                        ui.controlsVisible = false
                    }
                )
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPlayerOverlaySheets(
    ui: VideoPlayerChromeState,
    videoWidth: Int,
    videoHeight: Int,
    availableTrackShortEdges: List<Int>,
    selectedQuality: VideoQualityOption,
    selectedWatchQualityChoice: WatchQualityChoice,
    fullscreenProxyProgress: Float?,
    fullscreenProxyTargetLabel: String?,
    fullscreenProxyError: String?,
    onSelectWatchQualityChoice: (WatchQualityChoice) -> Unit,
    onCancelFullscreenProxy: () -> Unit,
    activeBufferSize: Pair<Int, Int>,
    onApplyVideoQualitySelection: (VideoQualityOption) -> Unit,
    autoplayEnabled: Boolean,
    autoSkipIntroOutro: Boolean,
    autoSkipSponsors: Boolean,
    autoRotateVideoEnabled: Boolean,
    playlistCount: Int,
    techSpec: com.example.photo.engine.player.VideoTechnicalSpec,
    sampleMimeType: String?,
    activeUri: Uri,
    resolvedStreamUri: Uri,
    activeTitle: String,
    activeFilePath: String,
    activeSizeBytes: Long,
    currentVideoId: Long,
    currentVideoDateAdded: Long,
    durationMs: Long,
    positionMs: Long,
    isVideoPaused: Boolean,
    canRenameVideo: Boolean,
    isPrivateVaultPlayback: Boolean,
    cloudOwnerSubId: String?,
    onEditVideoClick: ((String, String, Long, Long) -> Unit)?,
    onHideVideo: ((String, String, String, Long, Long) -> Unit)?,
    exoPlayer: ExoPlayer,
    externalSubtitleUri: Uri?,
    externalSubtitleName: String?,
    audioDelayMs: Long,
    subtitleDelayMs: Long,
    audioDelayProcessor: com.example.photo.engine.player.AudioDelayAudioProcessor,
    dubJob: Job?,
    dubMixer: DubbedAudioMixer,
    isAiCaptionsEnabled: Boolean,
    aiCaptionCues: List<SubtitleCue>,
    loadedExternalCues: List<SubtitleCue>,
    selectedCaptionSpeechLang: CaptionSpeechLanguage,
    sourceTranslateLangCode: String,
    targetTranslateLangCode: String,
    captionProgress: CaptionProgressState,
    isTranslatedSubtitlesActive: Boolean,
    isAiDubbingEnabled: Boolean,
    dubSourceLangCode: String,
    dubTargetLangCode: String,
    dubVoiceGender: DubVoiceGender,
    dubOriginalBgmVolume: Float,
    dubProgress: DubbingProgressState,
    dubCues: List<DubCue>,
    dualSubtitlesEnabled: Boolean,
    secondarySubtitleLangCode: String,
    videoChapters: List<VideoChapter>,
    loopingChapterIndex: Int?,
    isGeneratingChapters: Boolean,
    abLoopRange: AbLoopRange,
    videoBookmarksCount: Int,
    selectedLutPreset: VideoLutPreset,
    safeViewLockFeatureEnabled: Boolean,
    context: Context,
    activity: Activity?,
    scope: kotlinx.coroutines.CoroutineScope,
    userPrefs: com.example.photo.data.UserPreferencesRepository,
    appPrefs: com.example.photo.data.AppPreferences,
    videoChapterRepository: VideoChapterRepository,
    sensorAutoRotateController: VideoAutoRotateController,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    onLaunchExternalSubtitlePicker: () -> Unit,
    onApplyExternalSubtitleToPlayer: (Uri, String, Long) -> Unit,
    onStartAutoGenerateCaptions: (CaptionSpeechLanguage) -> Unit,
    onStartTranslateSubtitles: (String, String) -> Unit,
    onCancelCaptionJob: () -> Unit,
    onStartAiDubbing: (String, String, DubVoiceGender) -> Unit,
    onCancelDubbingJob: () -> Unit,
    onUpdatePositionMs: (Long) -> Unit,
    onDisableAiDubbing: () -> Unit,
    onDisableAiCaptionsAndTranslation: () -> Unit,
    onClearExternalSubtitle: () -> Unit,
    onUpdateAudioDelayMs: (Long) -> Unit,
    onUpdateSubtitleDelayMs: (Long) -> Unit,
    onUpdateDubBgmVolume: (Float) -> Unit,
    onUpdateDualSubtitles: (Boolean) -> Unit,
    onUpdateSecondaryLang: (String) -> Unit,
    onUpdateSkipSilences: (Boolean) -> Unit,
    onUpdateGeneratingChapters: (Boolean) -> Unit,
    onUpdateVideoChapters: (List<VideoChapter>) -> Unit,
    onUpdateLoopingChapterIndex: (Int?) -> Unit,
    onUpdateAbLoopRange: (AbLoopRange) -> Unit,
    onUpdateLutPreset: (VideoLutPreset) -> Unit,
    onWatermarkSaved: ((Uri, Boolean) -> Unit)? = null
) {
    val nativeShortEdge = VideoQualityController.resolveCanonicalShortEdge(videoWidth, videoHeight)
    val effectiveMaxShortEdge = VideoQualityController.resolveEffectiveSourceMaxShortEdge(
        nativeShortEdgePx = nativeShortEdge,
        availableTrackShortEdges = availableTrackShortEdges
    )
    when (ui.activeSheet) {
        PlayerOverlaySheet.EPISODES -> Unit
        PlayerOverlaySheet.MORE -> {
            PlayerMoreSettingsGlassSheet(
                isLandscape = ui.isLandscape,
                selectedQuality = selectedQuality,
                sourceMaxShortEdgePx = effectiveMaxShortEdge,
                autoplayEnabled = autoplayEnabled,
                autoSkipIntroOutro = autoSkipIntroOutro,
                loopMode = ui.loopMode,
                sleepTimerMode = ui.sleepTimerMode,
                sleepRemainingSeconds = ui.sleepRemainingSeconds,
                isOneHandMode = ui.isOnTheGoMode,
                playlistCount = playlistCount,
                badgeSummary = techSpec.badgeSummary,
                canEditVideo = onEditVideoClick != null,
                onEditVideo = {
                    ui.activeSheet = PlayerOverlaySheet.NONE
                    val curPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    exoPlayer.pause()
                    onEditVideoClick?.invoke(activeUri.toString(), activeTitle, curPos, durationMs)
                },
                canCleanWatermark = !isPrivateVaultPlayback && !ui.isSafeViewLocked && !ui.isAudioOnlyMode,
                onCleanWatermark = {
                    if (!ui.isSafeViewLocked) {
                        exoPlayer.pause()
                        ui.activeSheet = PlayerOverlaySheet.WATERMARK
                    }
                },
                canRenameVideo = canRenameVideo,
                onRenameVideo = {
                    ui.activeSheet = PlayerOverlaySheet.NONE
                    ui.showRenameVideoDialog = true
                },
                canHideVideo = !isPrivateVaultPlayback && cloudOwnerSubId.isNullOrBlank() && onHideVideo != null,
                onHideVideo = {
                    ui.activeSheet = PlayerOverlaySheet.NONE
                    exoPlayer.pause()
                    onHideVideo?.invoke(activeUri.toString(), activeTitle, activeFilePath, durationMs, activeSizeBytes)
                },
                onOpenQuality = { ui.activeSheet = PlayerOverlaySheet.QUALITY },
                onToggleAutoplay = { checked ->
                    scope.launch { userPrefs.setVideoAutoplayEnabled(checked) }
                    ui.showStatusToast(if (checked) "Autoplay ON" else "Autoplay OFF")
                },
                onToggleAutoSkipIntroOutro = { checked ->
                    appPrefs.setAutoSkipIntroOutro(checked)
                    ui.showStatusToast(if (checked) "Auto-Skip Intro & Outro ON" else "Auto-Skip Intro & Outro OFF")
                },
                autoRotateVideoEnabled = autoRotateVideoEnabled,
                onToggleAutoRotateVideo = { checked ->
                    appPrefs.setVideoAutoRotateEnabled(checked)
                    ui.showManualRotatePrompt = false
                    if (checked && !ui.isOrientationLocked) {
                        sensorAutoRotateController.resetLastDispatched()
                    }
                    ui.showStatusToast(if (checked) "Auto-Rotate Video ON" else "Auto-Rotate Video OFF")
                },
                isOrientationLocked = ui.isOrientationLocked,
                onToggleOrientationLock = { checked ->
                    ui.isOrientationLocked = checked
                    ui.showManualRotatePrompt = false
                    if (checked) {
                        activity?.requestedOrientation = VideoOrientationPolicy.resolveSafeLockOrientation(
                            isCurrentlyLandscape = ui.isLandscape,
                            lastSensorOrientation = ui.lastStableSensorOrientation
                        )
                        ui.showStatusToast("Orientation locked")
                    } else {
                        sensorAutoRotateController.resetLastDispatched()
                        ui.showStatusToast("Orientation unlocked")
                    }
                },
                onToggleLoop = { checked ->
                    val next = if (checked) VideoLoopMode.ONE else VideoLoopMode.OFF
                    ui.loopMode = next
                    ui.showStatusToast(next.label)
                },
                onCycleLoopMode = {
                    val next = ui.loopMode.next()
                    ui.loopMode = next
                    ui.showStatusToast(next.label)
                },
                onSelectLoopMode = { mode ->
                    ui.loopMode = mode
                    ui.showStatusToast(mode.label)
                },
                decoderMode = ui.decoderMode,
                onSelectDecoderMode = { mode ->
                    if (ui.decoderMode != mode) {
                        ui.pendingDecoderRestorePosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        ui.pendingDecoderRestorePlaying = exoPlayer.playWhenReady || exoPlayer.isPlaying
                        ui.decoderMode = mode
                    }
                    ui.showStatusToast("Decoder: ${mode.badge}")
                },
                onOpenSleepTimer = { ui.activeSheet = PlayerOverlaySheet.SLEEP },
                onToggleOneHandMode = { checked ->
                    ui.isOnTheGoMode = checked
                    ui.showStatusToast(if (checked) "One-Hand mode ON" else "One-Hand mode OFF")
                },
                initialTmdbToken = appPrefs.tmdbReadToken.value,
                onSaveTmdbToken = { token ->
                    appPrefs.setTmdbReadToken(token)
                    ui.showStatusToast(
                        if (token.isBlank()) "TMDB ClearLogo token cleared" else "TMDB ClearLogo token saved"
                    )
                },
                initialFanartApiKey = appPrefs.fanartApiKey.value,
                onSaveFanartApiKey = { key ->
                    appPrefs.setFanartApiKey(key)
                    ui.showStatusToast(
                        if (key.isBlank()) "Fanart.tv ClearLogo key cleared" else "Fanart.tv ClearLogo key saved"
                    )
                },
                chaptersCount = videoChapters.size,
                canGenerateAutoChapters = VideoChapterRepository.canGenerateAutoChapters(durationMs),
                isGeneratingChapters = isGeneratingChapters,
                onOpenOrGenerateChapters = {
                    if (videoChapters.isNotEmpty()) {
                        ui.activeSheet = PlayerOverlaySheet.CHAPTERS
                    } else if (!isGeneratingChapters && VideoChapterRepository.canGenerateAutoChapters(durationMs)) {
                        onUpdateGeneratingChapters(true)
                        ui.showStatusToast("Generating AI chapters...")
                        scope.launch {
                            val generated = videoChapterRepository.generateAutoChapters(
                                videoUri = activeUri,
                                filePath = activeFilePath,
                                durationMs = durationMs,
                                cachedTranscriptCues = aiCaptionCues
                            )
                            onUpdateGeneratingChapters(false)
                            if (generated.isNotEmpty()) {
                                onUpdateVideoChapters(generated)
                                ui.activeSheet = PlayerOverlaySheet.CHAPTERS
                            } else {
                                ui.showStatusToast("No clear topic boundaries detected")
                            }
                        }
                    }
                },
                onOpenMoreVideos = {
                    ui.activeSheet = PlayerOverlaySheet.NONE
                    ui.controlsVisible = false
                    ui.showMoreVideosOverlay = true
                },
                onGrabSharpFrame = {
                    if (!ui.sharpFrameCaptureInProgress) {
                        ui.sharpFrameCaptureInProgress = true
                        val capturePos = exoPlayer.currentPosition.coerceAtLeast(0L)
                        val totalDur = exoPlayer.duration.coerceAtLeast(durationMs)
                        ui.activeSheet = PlayerOverlaySheet.NONE
                        ui.showStatusToast("Evaluating ±15 sharpest frames...")
                        scope.launch {
                            val captured = SharpFrameExtractor.grabSharpestFrameAndSave(
                                context = context,
                                videoUri = activeUri,
                                filePath = activeFilePath,
                                centerPositionMs = capturePos,
                                durationMs = totalDur
                            )
                            ui.sharpFrameCaptureInProgress = false
                            if (captured != null) {
                                ui.sharpFrameToast = captured
                                InstantMediaSyncEngine.requestSync(
                                    debounceMs = 0L,
                                    isVideo = false,
                                    isResumeSweep = false
                                )
                            } else {
                                ui.showStatusToast("Unable to extract sharp frame from this stream")
                            }
                        }
                    }
                },
                abLoopRange = abLoopRange,
                canGoogleLensFrame = isVideoPaused && !ui.isSafeViewLocked && !ui.isAudioOnlyMode && !isPrivateVaultPlayback,
                onGoogleLensFrame = {
                    if (!ui.isSafeViewLocked) {
                        val capturePosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                        ui.activeSheet = PlayerOverlaySheet.NONE
                        ui.showStatusToast("Capturing paused frame for Google Lens...")
                        scope.launch {
                            val frameUri = PausedFrameOcrEngine.extractPausedFrameShareUri(
                                context = context,
                                videoUri = activeUri,
                                filePath = activeFilePath,
                                positionMs = capturePosMs
                            )
                            if (frameUri == null) {
                                ui.showStatusToast("Unable to capture paused frame")
                            } else {
                                val res = com.example.photo.engine.viewer.launchGoogleLens(context, frameUri)
                                if (res == com.example.photo.engine.viewer.GoogleLensLaunchResult.UNAVAILABLE) {
                                    ui.showStatusToast("Google Lens app not installed")
                                }
                            }
                        }
                    }
                },
                onSetLoopA = {
                    val ms = exoPlayer.currentPosition.coerceAtLeast(0L)
                    onUpdateAbLoopRange(abLoopRange.withPointA(ms))
                    ui.showStatusToast("Loop Point A set at ${VideoMediaItem.formatDuration(ms)}")
                },
                onSetLoopB = {
                    val ms = exoPlayer.currentPosition.coerceAtLeast(0L)
                    onUpdateAbLoopRange(abLoopRange.withPointB(ms))
                    ui.activeSheet = PlayerOverlaySheet.NONE
                    ui.showStatusToast("Looping A–B segment")
                },
                onClearAbLoop = {
                    onUpdateAbLoopRange(AbLoopRange())
                    ui.showStatusToast("A–B loop cleared")
                },
                bookmarksCount = videoBookmarksCount,
                onPinBookmark = {
                    val ms = exoPlayer.currentPosition.coerceAtLeast(0L)
                    ui.activeSheet = PlayerOverlaySheet.NONE
                    ui.bookmarkPendingTsMs = ms
                    ui.bookmarkDraftNote = ""
                    ui.showAddBookmarkDialog = true
                },
                selectedLutPreset = selectedLutPreset,
                onOpenLutPicker = { ui.activeSheet = PlayerOverlaySheet.LUT },
                onOpenQuickDigest = { ui.activeSheet = PlayerOverlaySheet.DIGEST },
                canSafeViewLock = safeViewLockFeatureEnabled,
                onActivateSafeViewLock = {
                    ui.activeSheet = PlayerOverlaySheet.NONE
                    ui.controlsVisible = false
                    ui.showMoreVideosOverlay = false
                    ui.showManualRotatePrompt = false
                    ui.isSafeViewLocked = true
                    ui.safeViewRevealToken += 1
                    activity?.requestedOrientation = VideoOrientationPolicy.resolveSafeLockOrientation(
                        isCurrentlyLandscape = ui.isLandscape,
                        lastSensorOrientation = ui.lastStableSensorOrientation
                    )
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onOpenFileInfo = { ui.activeSheet = PlayerOverlaySheet.INFO },
                onDismiss = { ui.activeSheet = PlayerOverlaySheet.NONE }
            )
        }

        PlayerOverlaySheet.QUALITY -> {
            val isAdaptiveFullscreen = remember(exoPlayer.currentTracks, resolvedStreamUri) {
                VideoQualityEngine.isMultiRenditionAdaptiveStream(exoPlayer, resolvedStreamUri)
            }
            val sourceResolutionLabel = remember(videoWidth, videoHeight, effectiveMaxShortEdge, isAdaptiveFullscreen) {
                when {
                    videoWidth > 0 && videoHeight > 0 && effectiveMaxShortEdge > 0 ->
                        "${videoWidth}×${videoHeight} (${effectiveMaxShortEdge}p)"
                    videoWidth > 0 && videoHeight > 0 ->
                        "${videoWidth}×${videoHeight}"
                    effectiveMaxShortEdge > 0 -> "${effectiveMaxShortEdge}p"
                    isAdaptiveFullscreen -> "Adaptive Stream"
                    else -> "Original"
                }
            }
            val proxyCacheDir = remember(context) { VideoQualityEngine.proxyCacheDir(context) }
            val mediaSignature = remember(currentVideoId, activeUri, activeSizeBytes, currentVideoDateAdded) {
                VideoQualityEngine.buildMediaSignature(
                    mediaId = currentVideoId,
                    sourceUri = activeUri,
                    fileSizeBytes = activeSizeBytes,
                    dateModifiedSec = currentVideoDateAdded
                )
            }
            val qualityChoices = remember(videoWidth, videoHeight, availableTrackShortEdges, isAdaptiveFullscreen) {
                VideoQualityEngine.availableChoicesForVideo(
                    nativeWidthPx = videoWidth,
                    nativeHeightPx = videoHeight,
                    availableTrackShortEdges = availableTrackShortEdges,
                    isAdaptiveStream = isAdaptiveFullscreen
                )
            }
            val qualityEntries = remember(
                qualityChoices,
                isAdaptiveFullscreen,
                mediaSignature,
                proxyCacheDir,
                fullscreenProxyProgress,
                selectedWatchQualityChoice
            ) {
                VideoQualityEngine.buildQualityEntries(
                    choices = qualityChoices,
                    isAdaptiveStream = isAdaptiveFullscreen,
                    mediaSignature = mediaSignature,
                    proxyCacheDirectory = proxyCacheDir
                )
            }
            VideoQualitySheet(
                entries = qualityEntries,
                selectedChoice = selectedWatchQualityChoice,
                isAdaptiveStream = isAdaptiveFullscreen,
                sourceResolutionLabel = sourceResolutionLabel,
                transcodeProgress = fullscreenProxyProgress,
                transcodeTargetLabel = fullscreenProxyTargetLabel,
                transcodeError = fullscreenProxyError,
                onSelectChoice = onSelectWatchQualityChoice,
                onCancelTranscode = onCancelFullscreenProxy,
                onDismiss = { ui.activeSheet = PlayerOverlaySheet.NONE }
            )
        }

        PlayerOverlaySheet.SPEED -> {
            VideoPlayerSpeedDialog(
                playbackSpeed = ui.playbackSpeed,
                onSelectSpeed = { spd ->
                    ui.playbackSpeed = spd
                    exoPlayer.setPlaybackSpeed(spd)
                    ui.activeSheet = PlayerOverlaySheet.NONE
                },
                onDismiss = { ui.activeSheet = PlayerOverlaySheet.NONE }
            )
        }

        PlayerOverlaySheet.ASPECT -> {
            VideoPlayerAspectDialog(
                aspectOption = ui.aspectOption,
                onSelectAspect = { opt ->
                    ui.aspectOption = opt
                    ui.resetZoomTransform()
                    ui.activeSheet = PlayerOverlaySheet.NONE
                },
                onDismiss = { ui.activeSheet = PlayerOverlaySheet.NONE }
            )
        }

        PlayerOverlaySheet.TRACKS -> {
            AudioSubtitlesSheet(
                initialFocusSection = ui.tracksFocusSection,
                audioTracks = ui.audioTracks,
                subtitleTracks = ui.subtitleTracks,
                externalSubtitleName = externalSubtitleName,
                subtitleSize = ui.subtitleTextSize,
                audioDelayMs = audioDelayMs,
                subtitleDelayMs = subtitleDelayMs,
                onSelectAudioTrack = { track ->
                    onDisableAiDubbing()
                    dubJob?.cancel()
                    dubMixer.reset { vol -> runCatching { exoPlayer.volume = vol } }
                    UniversalPlayerFactory.selectTrack(exoPlayer, C.TRACK_TYPE_AUDIO, track)
                    ui.activeSheet = PlayerOverlaySheet.NONE
                },
                onSelectSubtitleTrack = { track ->
                    onDisableAiCaptionsAndTranslation()
                    UniversalPlayerFactory.disableTrackType(exoPlayer, C.TRACK_TYPE_TEXT, false)
                    UniversalPlayerFactory.selectTrack(exoPlayer, C.TRACK_TYPE_TEXT, track)
                    ui.activeSheet = PlayerOverlaySheet.NONE
                },
                onDisableSubtitles = {
                    onCancelCaptionJob()
                    onDisableAiCaptionsAndTranslation()
                    onClearExternalSubtitle()
                    UniversalPlayerFactory.disableTrackType(exoPlayer, C.TRACK_TYPE_TEXT, true)
                    ui.activeSheet = PlayerOverlaySheet.NONE
                },
                onPickExternalSubtitle = onLaunchExternalSubtitlePicker,
                onSelectSubtitleSize = { ui.subtitleTextSize = it },
                onAdjustAudioDelayMs = { nextDelayMs ->
                    val minBound = if (isAiDubbingEnabled) -30_000L else 0L
                    val clamped = nextDelayMs.coerceIn(minBound, 30_000L)
                    onUpdateAudioDelayMs(clamped)
                    audioDelayProcessor.delayMs = clamped.coerceAtLeast(0L)
                    val sign = if (clamped > 0L) "+" else ""
                    ui.showStatusToast("Audio delay: ${sign}${clamped} ms")
                },
                onAdjustSubtitleDelayMs = { nextDelayMs ->
                    val nextDelay = nextDelayMs.coerceIn(-30_000L, 30_000L)
                    onUpdateSubtitleDelayMs(nextDelay)
                    val extUri = externalSubtitleUri
                    if (isAiCaptionsEnabled && aiCaptionCues.isNotEmpty()) {
                        ui.showStatusToast("Subtitle delay: ${nextDelay} ms")
                    } else if (extUri != null) {
                        onApplyExternalSubtitleToPlayer(extUri, externalSubtitleName ?: "External Subtitle", nextDelay)
                        ui.showStatusToast("Subtitle delay: ${nextDelay} ms")
                    } else {
                        ui.showStatusToast("Subtitle delay applies to auto-captions & loaded .srt/.vtt")
                    }
                },
                onDismiss = { ui.activeSheet = PlayerOverlaySheet.NONE },
                isAiCaptionsActive = isAiCaptionsEnabled,
                isTranslatedActive = isTranslatedSubtitlesActive,
                aiCueCount = aiCaptionCues.size,
                selectedSpeechLanguage = selectedCaptionSpeechLang,
                sourceTranslateLanguageCode = sourceTranslateLangCode,
                targetTranslateLanguageCode = targetTranslateLangCode,
                captionProgress = captionProgress,
                onAutoGenerateCaptions = onStartAutoGenerateCaptions,
                onTranslateSubtitles = onStartTranslateSubtitles,
                onCancelCaptionJob = onCancelCaptionJob,
                isAiDubbingActive = isAiDubbingEnabled,
                dubSourceLanguageCode = dubSourceLangCode,
                dubTargetLanguageCode = dubTargetLangCode,
                dubVoiceGender = dubVoiceGender,
                dubOriginalBgmVolume = dubOriginalBgmVolume,
                dubProgress = dubProgress,
                dubCueCount = dubCues.size,
                onStartAiDubbing = onStartAiDubbing,
                onChangeDubBgmVolume = { vol -> onUpdateDubBgmVolume(vol.coerceIn(0f, 1f)) },
                onCancelDubbingJob = onCancelDubbingJob,
                autoSkipIntroOutro = autoSkipIntroOutro,
                onToggleAutoSkipIntroOutro = { checked ->
                    appPrefs.setAutoSkipIntroOutro(checked)
                    ui.showStatusToast(if (checked) "Auto-Skip Intro & Outro ON" else "Auto-Skip Intro & Outro OFF")
                },
                autoSkipSponsors = autoSkipSponsors,
                onToggleAutoSkipSponsors = { checked ->
                    appPrefs.setAutoSkipSponsors(checked)
                    ui.showStatusToast(if (checked) "Auto-Skip Sponsors ON" else "Auto-Skip Sponsors OFF")
                },
                dualSubtitlesEnabled = dualSubtitlesEnabled,
                onToggleDualSubtitles = { checked ->
                    onUpdateDualSubtitles(checked)
                    ui.showStatusToast(if (checked) "Dual-Subtitle Learning ON" else "Dual-Subtitle Learning OFF")
                },
                secondarySubtitleLangCode = secondarySubtitleLangCode,
                onSelectSecondaryLanguage = { langCode ->
                    onUpdateSecondaryLang(langCode)
                    onUpdateDualSubtitles(true)
                },
                nightModeEnabled = ui.nightModeEnabled,
                onToggleNightMode = { enabled ->
                    ui.nightModeEnabled = enabled
                    ui.showStatusToast(if (enabled) "Night Mode DRC ON" else "Night Mode DRC OFF")
                },
                voiceBoostEnabled = ui.voiceBoostEnabled,
                onToggleVoiceBoost = { enabled ->
                    ui.voiceBoostEnabled = enabled
                    ui.showStatusToast(if (enabled) "Voice Boost (1-4 kHz) ON" else "Voice Boost OFF")
                },
                skipSilencesEnabled = ui.skipSilencesEnabled,
                onToggleSkipSilences = { enabled ->
                    ui.skipSilencesEnabled = enabled
                    onUpdateSkipSilences(enabled)
                    if (!enabled) {
                        exoPlayer.setPlaybackSpeed(ui.playbackSpeed)
                    }
                    ui.showStatusToast(if (enabled) "Skip Silences (2.5x) ON" else "Skip Silences OFF")
                }
            )
        }

        PlayerOverlaySheet.SLEEP -> {
            SleepTimerSheet(
                currentMode = ui.sleepTimerMode,
                remainingSeconds = ui.sleepRemainingSeconds,
                selectedPresetMinutes = ui.sleepSelectedMinutes,
                onSelectOff = {
                    ui.sleepTimerMode = SleepTimerMode.OFF
                    ui.sleepRemainingSeconds = 0
                    ui.sleepSelectedMinutes = 0
                    ui.sleepTimerToken += 1
                    ui.activeSheet = PlayerOverlaySheet.NONE
                    ui.showStatusToast("Sleep timer off")
                },
                onSelectMinutes = { mins ->
                    val clamped = UniversalPlayerFactory.clampSleepMinutes(mins)
                    ui.sleepSelectedMinutes = clamped
                    ui.sleepRemainingSeconds = clamped * 60
                    ui.sleepTimerMode = SleepTimerMode.MINUTES
                    ui.sleepTimerToken += 1
                    ui.activeSheet = PlayerOverlaySheet.NONE
                    ui.showStatusToast("Sleep timer: $clamped min")
                },
                onSelectEndOfVideo = {
                    ui.sleepTimerMode = SleepTimerMode.END_OF_VIDEO
                    ui.sleepRemainingSeconds = 0
                    ui.sleepSelectedMinutes = 0
                    ui.sleepTimerToken += 1
                    ui.activeSheet = PlayerOverlaySheet.NONE
                    ui.showStatusToast("Sleep timer: End of video")
                },
                onDismiss = { ui.activeSheet = PlayerOverlaySheet.NONE }
            )
        }

        PlayerOverlaySheet.INFO -> {
            VideoPlayerInfoDialog(
                activeTitle = activeTitle,
                activeUri = activeUri,
                activeFilePath = activeFilePath,
                activeSizeBytes = activeSizeBytes,
                currentVideoId = currentVideoId,
                videoWidth = videoWidth,
                videoHeight = videoHeight,
                durationMs = durationMs,
                techSpec = techSpec,
                sampleMimeType = sampleMimeType,
                canRenameVideo = canRenameVideo,
                canHideVideo = !isPrivateVaultPlayback && cloudOwnerSubId.isNullOrBlank() && onHideVideo != null,
                onRenameClick = {
                    ui.activeSheet = PlayerOverlaySheet.NONE
                    ui.showRenameVideoDialog = true
                },
                onHideClick = {
                    ui.activeSheet = PlayerOverlaySheet.NONE
                    exoPlayer.pause()
                    onHideVideo?.invoke(activeUri.toString(), activeTitle, activeFilePath, durationMs, activeSizeBytes)
                },
                onDismiss = { ui.activeSheet = PlayerOverlaySheet.NONE }
            )
        }

        PlayerOverlaySheet.CHAPTERS -> {
            val activeIdx = VideoChapterMath.findActiveChapterIndex(videoChapters, positionMs)
            ChaptersDrawerSheet(
                isLandscape = ui.isLandscape,
                chapters = videoChapters,
                activeChapterIndex = activeIdx,
                loopingChapterIndex = loopingChapterIndex,
                onSeekToChapter = { chapter ->
                    if (loopingChapterIndex != null && loopingChapterIndex != chapter.index) {
                        onUpdateLoopingChapterIndex(null)
                    }
                    exoPlayer.seekTo(chapter.startMs)
                    onUpdatePositionMs(chapter.startMs)
                },
                onToggleLoopChapter = { chapter ->
                    val nextLoop = if (loopingChapterIndex == chapter.index) null else chapter.index
                    onUpdateLoopingChapterIndex(nextLoop)
                    if (nextLoop != null) {
                        val cur = exoPlayer.currentPosition.coerceAtLeast(0L)
                        if (cur < chapter.startMs || cur >= chapter.endMs) {
                            exoPlayer.seekTo(chapter.startMs)
                            onUpdatePositionMs(chapter.startMs)
                        }
                        ui.showStatusToast("Looping chapter: ${chapter.title}")
                    } else {
                        ui.showStatusToast("Chapter loop OFF")
                    }
                },
                onShareChapterTimestamp = { chapter ->
                    val ts = VideoChapterMath.formatChapterTimestamp(chapter.startMs)
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, activeTitle)
                        putExtra(Intent.EXTRA_TEXT, "$activeTitle • $ts — ${chapter.title}")
                    }
                    runCatching {
                        context.startActivity(Intent.createChooser(shareIntent, "Share chapter timestamp"))
                    }.onFailure {
                        ui.showStatusToast("Unable to share chapter")
                    }
                },
                onLoadChapterThumbnail = { chapter ->
                    val path = videoChapterRepository.loadOrExtractChapterThumbnail(
                        videoUri = activeUri,
                        filePath = activeFilePath,
                        chapter = chapter,
                        durationMs = durationMs
                    )
                    if (!path.isNullOrBlank()) {
                        onUpdateVideoChapters(
                            videoChapters.map { ch ->
                                if (ch.index == chapter.index) ch.copy(thumbnailPath = path) else ch
                            }
                        )
                    }
                    path
                },
                onOpenQuickDigest = { ui.activeSheet = PlayerOverlaySheet.DIGEST },
                onDismiss = { ui.activeSheet = PlayerOverlaySheet.NONE }
            )
        }

        PlayerOverlaySheet.DIGEST -> {
            VideoDigestSheet(
                cues = aiCaptionCues.ifEmpty { loadedExternalCues },
                chapters = videoChapters,
                onJumpToTimestamp = { tsMs ->
                    exoPlayer.seekTo(tsMs)
                    onUpdatePositionMs(tsMs)
                    ui.activeSheet = PlayerOverlaySheet.NONE
                },
                onDismiss = { ui.activeSheet = PlayerOverlaySheet.NONE }
            )
        }

        PlayerOverlaySheet.WATERMARK -> {
            VideoWatermarkSheet(
                videoUri = activeUri,
                filePath = activeFilePath,
                videoTitle = activeTitle,
                onDismiss = { ui.activeSheet = PlayerOverlaySheet.NONE },
                onExportCompleted = { savedUri, overwrote ->
                    onWatermarkSaved?.invoke(savedUri, overwrote)
                    ui.showStatusToast(
                        if (overwrote) "Watermark removed & original updated" else "Saved cleaned video copy"
                    )
                }
            )
        }

        PlayerOverlaySheet.LUT -> {
            VideoPlayerLutSheet(
                isLandscape = ui.isLandscape,
                selectedLutPreset = selectedLutPreset,
                isExportingLutVideo = ui.isExportingLutVideo,
                onSelectPreset = { preset ->
                    onUpdateLutPreset(preset)
                    ui.showStatusToast("LUT: ${preset.label}")
                },
                onExportGradedVideo = { preset ->
                    ui.isExportingLutVideo = true
                    scope.launch {
                        val exportedUri = VideoLutEffectsEngine.exportVideoWithLut(
                            context = context,
                            sourceUri = activeUri,
                            preset = preset,
                            baseTitle = activeTitle.substringBeforeLast('.')
                        )
                        ui.isExportingLutVideo = false
                        if (exportedUri != null) {
                            InstantMediaSyncEngine.requestSync(
                                debounceMs = 0L,
                                isVideo = true,
                                isResumeSweep = false
                            )
                            ui.showStatusToast("Saved graded MP4 to Movies/Glimpse_LUT")
                        } else {
                            ui.showStatusToast("Unable to export LUT video")
                        }
                    }
                },
                onDismiss = { ui.activeSheet = PlayerOverlaySheet.NONE }
            )
        }

        PlayerOverlaySheet.NONE -> Unit
    }
}

private val SUBTITLE_TIMESTAMP_REGEX = Regex("(\\d{2}):(\\d{2}):(\\d{2})([,.])(\\d{3})")

internal fun shiftSubtitleTimestamps(rawText: String, delayMs: Long): String {
    if (delayMs == 0L || rawText.isBlank()) return rawText
    return SUBTITLE_TIMESTAMP_REGEX.replace(rawText) { match ->
        val h = match.groupValues[1].toLongOrNull() ?: 0L
        val m = match.groupValues[2].toLongOrNull() ?: 0L
        val s = match.groupValues[3].toLongOrNull() ?: 0L
        val sep = match.groupValues[4]
        val ms = match.groupValues[5].toLongOrNull() ?: 0L
        val totalMs = ((h * 3_600_000L) + (m * 60_000L) + (s * 1_000L) + ms + delayMs).coerceAtLeast(0L)
        val outH = totalMs / 3_600_000L
        val outM = (totalMs % 3_600_000L) / 60_000L
        val outS = (totalMs % 60_000L) / 1_000L
        val outMs = totalMs % 1_000L
        String.format(Locale.US, "%02d:%02d:%02d%s%03d", outH, outM, outS, sep, outMs)
    }
}

internal fun shiftSrtTimestamps(rawSrt: String, delayMs: Long): String =
    shiftSubtitleTimestamps(rawSrt, delayMs)

private fun resolveDocumentDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')
}

@Composable
private fun PlayerGlassCircleButton(
    icon: ImageVector,
    size: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp = 20.dp,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(size)
            .graphicsLayer { alpha = if (enabled) 1f else 0.36f }
            .clip(CircleShape)
            .background(Color(0x9E111116))
            .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun SkipFifteenGlassButton(
    isForward: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(Color(0x9E111116))
            .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Replay,
            contentDescription = if (isForward) "Forward 15 seconds" else "Rewind 15 seconds",
            tint = Color.White,
            modifier = Modifier
                .size(28.dp)
                .graphicsLayer { scaleX = if (isForward) -1f else 1f }
        )
        Text(
            text = "15",
            style = MaterialTheme.typography.labelSmall.copy(
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

@Composable
private fun AudioOnlyVisualizerSurface(
    video: VideoMediaItem,
    isPlaying: Boolean,
    isLandscape: Boolean,
    onSwitchToVideo: () -> Unit
) {
    val context = LocalContext.current
    val thumbModel = remember(video.id, video.uri, video.filePath) {
        MediaVideoThumbModel(video.id, video.uri, video.filePath)
    }
    val infinite = rememberInfiniteTransition(label = "audio_eq")
    val barFactors = listOf(
        infinite.animateFloat(
            initialValue = 0.28f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(tween(420), RepeatMode.Reverse),
            label = "b0"
        ),
        infinite.animateFloat(
            initialValue = 0.72f,
            targetValue = 0.30f,
            animationSpec = infiniteRepeatable(tween(540), RepeatMode.Reverse),
            label = "b1"
        ),
        infinite.animateFloat(
            initialValue = 0.40f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(tween(360), RepeatMode.Reverse),
            label = "b2"
        ),
        infinite.animateFloat(
            initialValue = 0.85f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(tween(480), RepeatMode.Reverse),
            label = "b3"
        ),
        infinite.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.88f,
            animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
            label = "b4"
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .padding(
                start = 24.dp,
                end = 24.dp,
                top = if (isLandscape) 44.dp else 56.dp,
                bottom = if (isLandscape) 136.dp else 164.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(if (isLandscape) 108.dp else 172.dp)
                .clip(CircleShape)
                .background(Color(0xFF101014))
                .border(1.5.dp, Color.White.copy(alpha = 0.26f), CircleShape)
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context).data(thumbModel).size(420).build(),
                imageLoader = AppImageLoader.get(context),
                contentDescription = video.filename,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Headphones,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(if (isLandscape) 32.dp else 44.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(if (isLandscape) 10.dp else 20.dp))

        // Animated AMOLED equalizer waveform bars
        Row(
            modifier = Modifier.height(if (isLandscape) 24.dp else 32.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            barFactors.forEach { state ->
                val frac = if (isPlaying) state.value else 0.22f
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .fillMaxHeight(frac)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.85f))
                )
            }
        }

        Spacer(modifier = Modifier.height(if (isLandscape) 8.dp else 12.dp))
        Text(
            text = "Audio Mode • Background playback active",
            style = MaterialTheme.typography.bodySmall.copy(color = Color.White.copy(alpha = 0.72f))
        )
        Spacer(modifier = Modifier.height(if (isLandscape) 10.dp else 14.dp))

        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(Color(0xD916161C))
                .border(1.dp, Color.White.copy(alpha = 0.26f), CircleShape)
                .clickable(onClick = onSwitchToVideo)
                .padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Outlined.Videocam, null, tint = Color.White, modifier = Modifier.size(16.dp))
            Text(
                text = "Switch to Video",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
    }
}

@Composable
private fun PlayerUtilityPill(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    showUnderline: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    centered: Boolean = false,
    compact: Boolean = false,
    isLandscapeWrapPill: Boolean = false
) {
    Row(
        modifier = modifier
            .height(if (isLandscapeWrapPill) 36.dp else 38.dp)
            .clip(CircleShape)
            .background(if (highlighted) Color.White else Color(0xB8111116))
            .border(
                1.dp,
                if (highlighted) Color.White else Color.White.copy(alpha = 0.22f),
                CircleShape
            )
            .clickable(onClick = onClick)
            .padding(
                horizontal = when {
                    isLandscapeWrapPill -> 14.dp
                    compact && centered -> 5.dp
                    compact -> 10.dp
                    centered -> 8.dp
                    else -> 13.dp
                }
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.spacedBy(
            when {
                isLandscapeWrapPill -> 6.dp
                compact -> 4.dp
                else -> 6.dp
            }
        )
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) Color.Black else Color.White,
            modifier = Modifier.size(
                when {
                    isLandscapeWrapPill -> 16.dp
                    compact -> 14.dp
                    else -> 15.dp
                }
            )
        )
        if (centered) {
            Spacer(modifier = Modifier.width(if (compact) 3.dp else 4.dp))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = if (highlighted) Color.Black else Color.White,
                    fontSize = when {
                        isLandscapeWrapPill -> 12.sp
                        compact -> 10.5.sp
                        else -> 11.5.sp
                    },
                    fontWeight = FontWeight.SemiBold
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            if (showUnderline) {
                Box(
                    modifier = Modifier
                        .padding(top = 1.dp)
                        .width(16.dp)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(if (highlighted) Color.Black else Color.White)
                )
            }
        }
    }
}

@Composable
private fun GlassHudPill(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xD9111116))
            .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = Color.White,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}

@Composable
private fun PlayerGlassActionCirclePill(
    icon: ImageVector,
    contentDescription: String,
    highlighted: Boolean,
    activeTint: Color = Color.White,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (highlighted) activeTint.copy(alpha = 0.22f) else Color(0xB8111116))
            .border(
                1.dp,
                if (highlighted) activeTint.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.22f),
                CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (highlighted) activeTint else Color.White,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun PlayerResponsiveSheetShell(
    isLandscape: Boolean,
    onDismiss: () -> Unit,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val sheetShape = if (isLandscape) {
        RoundedCornerShape(24.dp)
    } else {
        RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(49f)
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
    ) {
        Column(
            modifier = Modifier
                .then(
                    if (isLandscape) {
                        Modifier
                            .align(Alignment.CenterEnd)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .displayCutoutPadding()
                            .padding(end = 16.dp, top = 12.dp, bottom = 12.dp)
                            .width(340.dp)
                    } else {
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(top = 48.dp)
                    }
                )
                .clip(sheetShape)
                .background(Color(0xF5141416))
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.28f), Color.White.copy(alpha = 0.09f))
                    ),
                    shape = sheetShape
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .then(if (!isLandscape) Modifier.navigationBarsPadding().displayCutoutPadding() else Modifier)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (!isLandscape) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 8.dp)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f))
                )
            }
            content()
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerMoreSettingsGlassSheet(
    isLandscape: Boolean,
    selectedQuality: VideoQualityOption,
    sourceMaxShortEdgePx: Int,
    autoplayEnabled: Boolean,
    autoSkipIntroOutro: Boolean = false,
    loopMode: VideoLoopMode,
    sleepTimerMode: SleepTimerMode,
    sleepRemainingSeconds: Int,
    isOneHandMode: Boolean,
    playlistCount: Int,
    badgeSummary: String,
    canEditVideo: Boolean = false,
    onEditVideo: () -> Unit = {},
    canCleanWatermark: Boolean = true,
    onCleanWatermark: () -> Unit = {},
    canRenameVideo: Boolean = false,
    onRenameVideo: () -> Unit = {},
    canHideVideo: Boolean = false,
    onHideVideo: () -> Unit = {},
    onOpenQuality: () -> Unit,
    onToggleAutoplay: (Boolean) -> Unit,
    onToggleAutoSkipIntroOutro: (Boolean) -> Unit = {},
    autoRotateVideoEnabled: Boolean = true,
    onToggleAutoRotateVideo: (Boolean) -> Unit = {},
    isOrientationLocked: Boolean = false,
    onToggleOrientationLock: (Boolean) -> Unit = {},
    onToggleLoop: (Boolean) -> Unit,
    onCycleLoopMode: () -> Unit,
    onSelectLoopMode: ((VideoLoopMode) -> Unit)? = null,
    decoderMode: VideoDecoderMode = VideoDecoderMode.AUTO,
    onSelectDecoderMode: ((VideoDecoderMode) -> Unit)? = null,
    onOpenSleepTimer: () -> Unit,
    onToggleOneHandMode: (Boolean) -> Unit,
    initialTmdbToken: String = "",
    onSaveTmdbToken: (String) -> Unit = {},
    initialFanartApiKey: String = "",
    onSaveFanartApiKey: (String) -> Unit = {},
    chaptersCount: Int = 0,
    canGenerateAutoChapters: Boolean = false,
    isGeneratingChapters: Boolean = false,
    onOpenOrGenerateChapters: () -> Unit = {},
    onOpenMoreVideos: () -> Unit,
    onGrabSharpFrame: () -> Unit = {},
    canGoogleLensFrame: Boolean = false,
    onGoogleLensFrame: () -> Unit = {},
    abLoopRange: AbLoopRange = AbLoopRange(),
    onSetLoopA: () -> Unit = {},
    onSetLoopB: () -> Unit = {},
    onClearAbLoop: () -> Unit = {},
    bookmarksCount: Int = 0,
    onPinBookmark: () -> Unit = {},
    selectedLutPreset: VideoLutPreset = VideoLutPreset.ORIGINAL,
    onOpenLutPicker: () -> Unit = {},
    onOpenQuickDigest: () -> Unit = {},
    canSafeViewLock: Boolean = false,
    onActivateSafeViewLock: () -> Unit = {},
    onOpenFileInfo: () -> Unit,
    onDismiss: () -> Unit
) {
    val sleepSubtitle = when (sleepTimerMode) {
        SleepTimerMode.OFF -> "Off • Auto fade-out timer"
        SleepTimerMode.MINUTES -> "Active (${UniversalPlayerFactory.formatSleepCountdown(sleepRemainingSeconds)} remaining)"
        SleepTimerMode.END_OF_VIDEO -> "Pause at end of video"
    }
    val qualitySubtitle = buildString {
        append(selectedQuality.title)
        if (sourceMaxShortEdgePx > 0) append(" • Native ${sourceMaxShortEdgePx}p")
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = Color(0xF5141416),
        contentColor = Color.White,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.35f))
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Player Utilities",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Done",
                    maxLines = 1,
                    softWrap = false,
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    ),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                contentPadding = PaddingValues(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {

        if (canEditVideo) {
            MoreSheetActionRow(
                icon = Icons.Outlined.Tune,
                title = "Edit Video",
                subtitle = "Trim, crop, filters, music & text overlays",
                highlighted = false,
                onClick = onEditVideo
            )
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        }

        if (canCleanWatermark) {
            MoreSheetActionRow(
                icon = Icons.Outlined.AutoAwesome,
                title = "Clean Watermark",
                subtitle = "Zero-flicker corner AI stamp & reverse alpha remover",
                highlighted = false,
                onClick = onCleanWatermark
            )
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        }

        if (canRenameVideo) {
            MoreSheetActionRow(
                icon = Icons.Rounded.DriveFileRenameOutline,
                title = "Rename",
                subtitle = "Update video filename & MediaStore entry",
                highlighted = false,
                onClick = onRenameVideo
            )
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        }

        // 0. Video Quality
        MoreSheetActionRow(
            icon = Icons.Outlined.HighQuality,
            title = "Video Quality",
            subtitle = qualitySubtitle,
            highlighted = selectedQuality != VideoQualityOption.AUTO,
            onClick = onOpenQuality
        )

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // 1. Autoplay Next
        MoreSheetToggleRow(
            icon = Icons.Outlined.PlaylistPlay,
            title = "Autoplay Next",
            subtitle = if (autoplayEnabled) "Plays next video automatically" else "Stops at end of video",
            checked = autoplayEnabled,
            onRowClick = { onToggleAutoplay(!autoplayEnabled) },
            onCheckedChange = onToggleAutoplay
        )

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        MoreSheetToggleRow(
            icon = Icons.Outlined.FastForward,
            title = "Auto-Skip Intro & Outro",
            subtitle = if (autoSkipIntroOutro) "Automatically jumps past openings & credits" else "Show interactive Skip pill button",
            checked = autoSkipIntroOutro,
            onRowClick = { onToggleAutoSkipIntroOutro(!autoSkipIntroOutro) },
            onCheckedChange = onToggleAutoSkipIntroOutro
        )

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        MoreSheetToggleRow(
            icon = Icons.Outlined.ScreenRotation,
            title = "Auto-Rotate Video",
            subtitle = if (autoRotateVideoEnabled) "Follows phone tilt automatically (even if system lock is on)" else "Shows temporary Rotate pill when phone tilts",
            checked = autoRotateVideoEnabled,
            onRowClick = { onToggleAutoRotateVideo(!autoRotateVideoEnabled) },
            onCheckedChange = onToggleAutoRotateVideo
        )

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        MoreSheetToggleRow(
            icon = Icons.Outlined.ScreenLockRotation,
            title = "Orientation Lock",
            subtitle = if (isOrientationLocked) "Locked in current screen orientation" else "Tap to lock current Portrait/Landscape angle",
            checked = isOrientationLocked,
            onRowClick = { onToggleOrientationLock(!isOrientationLocked) },
            onCheckedChange = onToggleOrientationLock
        )

        var showTmdbDialog by remember { mutableStateOf(false) }
        val hasAnyLogoKey = initialFanartApiKey.isNotBlank() || initialTmdbToken.isNotBlank()
        MoreSheetActionRow(
            icon = Icons.Outlined.Info,
            title = "Title ClearLogo (Fanart / TMDB)",
            subtitle = when {
                initialFanartApiKey.isNotBlank() -> "Fanart.tv PNG ClearLogos + zero-key TVmaze active"
                initialTmdbToken.isNotBlank() -> "TMDB ClearLogos + zero-key TVmaze active"
                else -> "TVmaze zero-key metadata ON • Add Fanart.tv / TMDB key for PNG logos"
            },
            highlighted = hasAnyLogoKey,
            onClick = { showTmdbDialog = true }
        )
        if (showTmdbDialog) {
            var draftFanartKey by remember { mutableStateOf(initialFanartApiKey) }
            var draftToken by remember { mutableStateOf(initialTmdbToken) }
            com.example.photo.ui.components.GlimpseAlertDialog(
                onDismissRequest = { showTmdbDialog = false },
                containerColor = Color(0xFF14151B),
                title = {
                    Text(
                        text = "Title ClearLogo Keys",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "TVmaze works automatically with zero API key. Paste a free Fanart.tv Personal API Key (only email needed) for transparent PNG ClearLogos, or an optional TMDB key as fallback.",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 12.sp
                        )
                        OutlinedTextField(
                            value = draftFanartKey,
                            onValueChange = { draftFanartKey = it },
                            singleLine = true,
                            label = { Text("Fanart.tv API Key (Recommended)") },
                            placeholder = { Text("Paste Fanart.tv Personal API Key") }
                        )
                        OutlinedTextField(
                            value = draftToken,
                            onValueChange = { draftToken = it },
                            singleLine = true,
                            label = { Text("TMDB API Key / Bearer Token (Optional)") },
                            placeholder = { Text("Optional TMDB fallback key") }
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onSaveFanartApiKey(draftFanartKey)
                            onSaveTmdbToken(draftToken)
                            showTmdbDialog = false
                        }
                    ) {
                        Text("Save", color = Color(0xFF60A5FA), fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showTmdbDialog = false }) {
                        Text("Cancel", color = Color.White.copy(alpha = 0.72f))
                    }
                }
            )
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // 2. Loop Video (Off | Current Video | All Videos)
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            MoreSheetToggleRow(
                icon = if (loopMode == VideoLoopMode.ONE) Icons.Outlined.RepeatOne else Icons.Outlined.Repeat,
                title = "Loop Playback",
                subtitle = when (loopMode) {
                    VideoLoopMode.OFF -> "Off • Stops after playback"
                    VideoLoopMode.ONE -> "Current Video • Repeat One active"
                    VideoLoopMode.ALL -> "All Videos • Repeat Queue active"
                },
                checked = loopMode != VideoLoopMode.OFF,
                onRowClick = onCycleLoopMode,
                onCheckedChange = onToggleLoop
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            ) {
                listOf(
                    VideoLoopMode.OFF to "Off",
                    VideoLoopMode.ONE to "Current Video",
                    VideoLoopMode.ALL to "All Videos"
                ).forEach { (option, shortLabel) ->
                    val selected = loopMode == option
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (selected) Color(0x3838BDF8) else Color.White.copy(alpha = 0.06f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (selected) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                if (onSelectLoopMode != null) {
                                    onSelectLoopMode(option)
                                } else {
                                    onToggleLoop(option != VideoLoopMode.OFF)
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = shortLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (selected) Color(0xFFE0F2FE) else Color.White.copy(alpha = 0.78f),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            ),
                            maxLines = 1
                        )
                    }
                }
            }
        }

        if (onSelectDecoderMode != null) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // 2b. Decoder Mode (Auto | HW | SW) moved out of video action bar cleanly into Settings
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            ) {
                MoreSheetActionRow(
                    icon = Icons.Outlined.Tune,
                    title = "Decoder Mode",
                    subtitle = decoderMode.label,
                    highlighted = decoderMode != VideoDecoderMode.AUTO,
                    onClick = {
                        val entries = VideoDecoderMode.entries
                        val next = entries[(decoderMode.ordinal + 1) % entries.size]
                        onSelectDecoderMode(next)
                    }
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                ) {
                    listOf(
                        VideoDecoderMode.AUTO to "Auto",
                        VideoDecoderMode.HARDWARE to "HW",
                        VideoDecoderMode.SOFTWARE to "SW"
                    ).forEach { (option, pillText) ->
                        val selected = decoderMode == option
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) Color(0x38F59E0B) else Color.White.copy(alpha = 0.06f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) Color(0xFFF59E0B) else Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelectDecoderMode(option) }
                                .padding(horizontal = 8.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = pillText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (selected) Color(0xFFFEF3C7) else Color.White.copy(alpha = 0.78f),
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // 3. Sleep Timer
        MoreSheetActionRow(
            icon = Icons.Outlined.Bedtime,
            title = "Sleep Timer",
            subtitle = sleepSubtitle,
            highlighted = sleepTimerMode != SleepTimerMode.OFF,
            onClick = onOpenSleepTimer
        )

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // 4. One-Hand Mode
        MoreSheetToggleRow(
            icon = Icons.Outlined.TouchApp,
            title = "One-Hand Mode",
            subtitle = "Shift controls down for thumb reach",
            checked = isOneHandMode,
            onRowClick = { onToggleOneHandMode(!isOneHandMode) },
            onCheckedChange = onToggleOneHandMode
        )

        if (chaptersCount > 0 || canGenerateAutoChapters) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            MoreSheetActionRow(
                icon = Icons.Outlined.PlaylistPlay,
                title = if (chaptersCount > 0) "Chapters ($chaptersCount)" else "Generate Chapters (AI)",
                subtitle = when {
                    chaptersCount > 0 -> "Jump to sections, share timestamps & loop chapters"
                    isGeneratingChapters -> "Analyzing speech & scene cuts on-device..."
                    else -> "Auto-segment video (>= 3 min) into topic chapters"
                },
                highlighted = chaptersCount > 0 || isGeneratingChapters,
                onClick = onOpenOrGenerateChapters
            )
        }

        if (playlistCount > 1) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // 5. More Videos
            MoreSheetActionRow(
                icon = Icons.Outlined.Videocam,
                title = "More Videos",
                subtitle = "$playlistCount videos in current folder",
                highlighted = false,
                onClick = onOpenMoreVideos
            )
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        MoreSheetActionRow(
            icon = Icons.Outlined.PhotoCamera,
            title = "Grab Sharp Frame",
            subtitle = "Zero-blur Laplacian best frame from ±15 frames",
            highlighted = false,
            onClick = onGrabSharpFrame
        )
        if (canGoogleLensFrame) {
            MoreSheetActionRow(
                icon = Icons.Rounded.CenterFocusStrong,
                title = "Google Lens",
                subtitle = "Visual search on current paused frame",
                highlighted = false,
                onClick = onGoogleLensFrame
            )
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // A-B Loop Study Control Row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Repeat,
                    contentDescription = null,
                    tint = if (abLoopRange.isActive) Color(0xFF60A5FA) else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "A–B Segment Loop",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    val abDesc = when {
                        abLoopRange.pointAMs != null && abLoopRange.pointBMs != null ->
                            "Looping ${VideoMediaItem.formatDuration(abLoopRange.pointAMs)} → ${VideoMediaItem.formatDuration(abLoopRange.pointBMs)}"
                        abLoopRange.pointAMs != null ->
                            "A set at ${VideoMediaItem.formatDuration(abLoopRange.pointAMs)} • Tap Set B"
                        else -> "Repeat any lecture or dance clip seamlessly"
                    }
                    Text(
                        text = abDesc,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlayerGlassFilterChip(
                    label = if (abLoopRange.pointAMs != null) "Reset A" else "Set A",
                    selected = abLoopRange.pointAMs != null,
                    onClick = onSetLoopA
                )
                PlayerGlassFilterChip(
                    label = if (abLoopRange.pointBMs != null) "Reset B" else "Set B",
                    selected = abLoopRange.pointBMs != null,
                    onClick = onSetLoopB
                )
                if (abLoopRange.pointAMs != null || abLoopRange.pointBMs != null) {
                    PlayerGlassFilterChip(
                        label = "Clear",
                        selected = false,
                        onClick = onClearAbLoop
                    )
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        MoreSheetActionRow(
            icon = Icons.Outlined.Bookmark,
            title = "Pin Study Bookmark (+ Note)",
            subtitle = if (bookmarksCount == 0) "Mark key timestamps on the seekbar" else "$bookmarksCount pinned on timeline",
            highlighted = bookmarksCount > 0,
            onClick = onPinBookmark
        )

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        MoreSheetActionRow(
            icon = Icons.Outlined.Palette,
            title = "Color LUT Filter",
            subtitle = "${selectedLutPreset.label} • Live OpenGL ES GPU shader",
            highlighted = selectedLutPreset != VideoLutPreset.ORIGINAL,
            onClick = onOpenLutPicker
        )

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        MoreSheetActionRow(
            icon = Icons.Outlined.PlaylistPlay,
            title = "3-Bullet Quick Digest",
            subtitle = "On-device AI video recap with jump timestamps",
            highlighted = false,
            onClick = onOpenQuickDigest
        )

        if (canSafeViewLock) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            MoreSheetActionRow(
                icon = Icons.Outlined.Lock,
                title = "Safe-View Lock (Pass Phone)",
                subtitle = "Lock screen on this video until Fingerprint / PIN unlock",
                highlighted = false,
                onClick = onActivateSafeViewLock
            )
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

        // 6. File Details & Info
        MoreSheetActionRow(
            icon = Icons.Outlined.Info,
            title = "File Details & Info",
            subtitle = badgeSummary.ifBlank { "Resolution, codec, bitrate & path" },
            highlighted = false,
            onClick = onOpenFileInfo
        )

        if (canHideVideo) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            MoreSheetActionRow(
                icon = Icons.Rounded.VisibilityOff,
                title = "Hide",
                subtitle = "Move video to Hidden Videos vault",
                highlighted = false,
                onClick = onHideVideo
            )
        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreSheetToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onRowClick: () -> Unit,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onRowClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) Color(0xFF60A5FA) else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                )
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = Color.White.copy(alpha = 0.65f)
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = Color.White,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = Color.White.copy(alpha = 0.22f)
            )
        )
    }
}

@Composable
private fun MoreSheetActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (highlighted) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.85f),
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                )
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = Color.White.copy(alpha = 0.65f)
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SpecInfoLine(key: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(key, color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            color = Color.White,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
