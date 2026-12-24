package com.example.photo.engine.player

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.db.dao.VideoProgressDao
import com.example.photo.navigation.Screen
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.random.Random

enum class YtWatchMode {
    HIDDEN,
    EXPANDED,
    MINI_WINDOW,
    MUSIC_ORB
}

enum class YtVideoCorner {
    TOP_START,
    TOP_END,
    BOTTOM_START,
    BOTTOM_END
}

enum class UpNextViewMode {
    COMPACT_LIST,
    LARGE_CARDS;

    fun toggle(): UpNextViewMode = when (this) {
        COMPACT_LIST -> LARGE_CARDS
        LARGE_CARDS -> COMPACT_LIST
    }

    companion object {
        fun fromKey(raw: String?): UpNextViewMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: COMPACT_LIST
        }
    }
}

data class YtFolderFilterSpec(
    val key: String,
    val label: String,
    val count: Int
)

/**
 * Pure, unit-testable navigation, queue, folder-filter, corner-snap, and formatting policy
 * for Glimpse's YouTube-style Watch Screen & Persistent Floating Mini-Player (`102302.jpg`–`102306.jpg`).
 */
object YtOriginRoutePolicy {
    const val KEY_ALL = "__ALL__"
    const val KEY_FAVORITES = "__FAVORITES__"

    fun folderDisplayName(video: VideoMediaItem): String =
        video.bucketName?.trim()?.takeIf { it.isNotBlank() } ?: "Other"

    fun folderFilterKey(folderName: String): String =
        "folder:${folderName.trim().lowercase(Locale.ROOT)}"

    fun buildFolderFilterChips(
        allVideos: List<VideoMediaItem>,
        favoriteVideoUris: Set<String>
    ): List<YtFolderFilterSpec> {
        val uniqueVideos = allVideos.distinctBy { it.uri.toString() }
        val chips = ArrayList<YtFolderFilterSpec>()
        chips += YtFolderFilterSpec(
            key = KEY_ALL,
            label = "All • ${uniqueVideos.size}",
            count = uniqueVideos.size
        )
        val favCount = uniqueVideos.count { it.uri.toString() in favoriteVideoUris }
        if (favCount >= 1) {
            chips += YtFolderFilterSpec(
                key = KEY_FAVORITES,
                label = "Favorites",
                count = favCount
            )
        }
        val folderGroups = uniqueVideos.groupBy { folderDisplayName(it) }
            .entries
            .sortedWith(
                compareByDescending<Map.Entry<String, List<VideoMediaItem>>> { it.value.size }
                    .thenBy { it.key.lowercase(Locale.ROOT) }
            )
        folderGroups.forEach { (folderName, groupVideos) ->
            chips += YtFolderFilterSpec(
                key = folderFilterKey(folderName),
                label = folderName,
                count = groupVideos.size
            )
        }
        return chips
    }

    fun filterVideosByFolderChip(
        allVideos: List<VideoMediaItem>,
        filterKey: String,
        favoriteVideoUris: Set<String>
    ): List<VideoMediaItem> {
        val uniqueVideos = allVideos.distinctBy { it.uri.toString() }
        return when (filterKey) {
            KEY_ALL -> uniqueVideos
            KEY_FAVORITES -> uniqueVideos.filter { it.uri.toString() in favoriteVideoUris }
            else -> uniqueVideos.filter { folderFilterKey(folderDisplayName(it)) == filterKey }
        }
    }

    fun routeKey(screen: Screen): String = when (screen) {
        is Screen.TabScreen -> "tab_${screen.tab.name}"
        is Screen.Videos -> "videos_hub"
        is Screen.VideoFolderDetail -> "video_folder_${screen.bucketId}"
        is Screen.RecentVideos -> "recent_videos"
        is Screen.CollectionDetail -> "collection_${screen.collectionId}"
        is Screen.CategoryDetail -> "category_${screen.categoryId}"
        is Screen.SpaceManager -> "space_manager"
        else -> screen::class.simpleName ?: screen.toString()
    }

    /**
     * Exact Origin-Screen Back-Navigation Persistence Rule:
     * - Keep `MINI_WINDOW` continuously alive across all forward/lateral navigation (`Home`, `Albums`,
     *   `Places`, `Search`, `Settings`, etc.) and when minimizing onto the origin screen itself.
     * - Auto-dismiss & release strictly when navigating from another screen BACK onto [originRouteKey].
     */
    fun shouldAutoDismissOnScreenChange(
        mode: YtWatchMode,
        originRouteKey: String?,
        previousRouteKey: String?,
        currentRouteKey: String
    ): Boolean {
        if (mode != YtWatchMode.MINI_WINDOW) return false
        if (originRouteKey.isNullOrBlank() || previousRouteKey.isNullOrBlank()) return false
        return previousRouteKey != originRouteKey && currentRouteKey == originRouteKey
    }

    /**
     * Builds the Up Next suggestion queue from filtered non-trashed videos.
     * When [currentVideo] belongs to [allVideos], pins it first followed by the rest ordered
     * newest-first (or deterministically shuffled). When filtering a folder that does not contain
     * [currentVideo], returns strictly that folder's videos so auto-next switches cleanly into it.
     */
    fun buildUpNextQueue(
        allVideos: List<VideoMediaItem>,
        currentVideo: VideoMediaItem,
        shuffled: Boolean,
        shuffleSeed: Long = 0L
    ): List<VideoMediaItem> {
        val pool = allVideos.distinctBy { it.uri.toString() }
        if (pool.isEmpty()) return emptyList()
        val activeEntry = pool.firstOrNull { it.uri.toString() == currentVideo.uri.toString() }
        val remaining = pool.filter { it.uri.toString() != currentVideo.uri.toString() }
        val orderedRest = if (shuffled) {
            val rng = if (shuffleSeed != 0L) Random(shuffleSeed) else Random(currentVideo.id xor 0x5DEECE66DL)
            remaining.shuffled(rng)
        } else {
            remaining.sortedByDescending { it.dateAdded }
        }
        return if (activeEntry != null) listOf(activeEntry) + orderedRest else orderedRest
    }

    fun snapToNearestCorner(
        centerX: Float,
        centerY: Float,
        containerWidthPx: Float,
        containerHeightPx: Float
    ): YtVideoCorner {
        val isRight = centerX >= containerWidthPx * 0.5f
        val isBottom = centerY >= containerHeightPx * 0.5f
        return when {
            !isRight && !isBottom -> YtVideoCorner.TOP_START
            isRight && !isBottom -> YtVideoCorner.TOP_END
            !isRight && isBottom -> YtVideoCorner.BOTTOM_START
            else -> YtVideoCorner.BOTTOM_END
        }
    }

    fun cornerOffsetPx(
        corner: YtVideoCorner,
        containerWidthPx: Float,
        containerHeightPx: Float,
        cardWidthPx: Float,
        cardHeightPx: Float,
        marginHorizontalPx: Float,
        marginTopPx: Float,
        marginBottomPx: Float
    ): Pair<Float, Float> {
        val minX = marginHorizontalPx
        val maxX = (containerWidthPx - cardWidthPx - marginHorizontalPx).coerceAtLeast(minX)
        val minY = marginTopPx
        val maxY = (containerHeightPx - cardHeightPx - marginBottomPx).coerceAtLeast(minY)
        return when (corner) {
            YtVideoCorner.TOP_START -> minX to minY
            YtVideoCorner.TOP_END -> maxX to minY
            YtVideoCorner.BOTTOM_START -> minX to maxY
            YtVideoCorner.BOTTOM_END -> maxX to maxY
        }
    }

    fun formatTimestamp(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L)) / 1000L
        val hrs = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hrs > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%d:%02d", mins, secs)
        }
    }
}

/**
 * Shared coordinator driving the YouTube-Style Collapsible Watch Screen (`102304.jpg`),
 * All-Videos Up Next Queue (`102303.jpg`), and Persistent Floating Corner Mini-Player (`102302.jpg`).
 */
@OptIn(UnstableApi::class)
@Stable
class YtVideoPlaybackController(
    private val appContext: Context,
    @Suppress("UNUSED_PARAMETER") scope: CoroutineScope,
    videoProgressDao: VideoProgressDao? = null
) {
    private var activeProgressDao: VideoProgressDao? = videoProgressDao
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaControllerFuture: ListenableFuture<MediaController>? = null
    private var boundMediaController: MediaController? = null
    var mode by mutableStateOf(YtWatchMode.HIDDEN)
        private set
    var currentVideo by mutableStateOf<VideoMediaItem?>(null)
        private set
    var queue by mutableStateOf<List<VideoMediaItem>>(emptyList())
        private set
    var selectedFolderFilterKey by mutableStateOf(YtOriginRoutePolicy.KEY_ALL)
        private set
    var isShuffled by mutableStateOf(false)
        private set
    var loopMode by mutableStateOf(VideoLoopMode.OFF)
        private set
    val isLooped: Boolean
        get() = loopMode != VideoLoopMode.OFF
    var isPlaying by mutableStateOf(false)
        private set
    var isMusicModeActive by mutableStateOf(false)
        private set
    var cameFromVideoSource by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var originRouteKey by mutableStateOf<String?>(null)
        private set
    var miniCorner by mutableStateOf(YtVideoCorner.BOTTOM_END)
        private set
    var decoderMode by mutableStateOf(VideoDecoderMode.AUTO)
        private set
    var audioTracks by mutableStateOf<List<MediaTrackChoice>>(emptyList())
        private set
    var subtitleTracks by mutableStateOf<List<MediaTrackChoice>>(emptyList())
        private set
    var externalSubtitleUri by mutableStateOf<Uri?>(null)
        private set
    var externalSubtitleName by mutableStateOf<String?>(null)
        private set
    var audioSyncOffsetMs by mutableLongStateOf(0L)
        private set
    var statsForNerdsEnabled by mutableStateOf(false)
        private set
    var telemetrySnapshot by mutableStateOf(StreamPlaybackTelemetry())
        private set
    var selectedQualityChoice by mutableStateOf(WatchQualityChoice.AUTO)
        private set
    var activeQualityEntries by mutableStateOf<List<WatchQualityEntry>>(emptyList())
        private set
    var isAdaptiveStreamPlayback by mutableStateOf(false)
        private set
    var isPlayingSmoothProxy by mutableStateOf(false)
        private set
    var proxyTranscodeProgress by mutableStateOf<Float?>(null)
        private set
    var proxyTranscodingTargetLabel by mutableStateOf<String?>(null)
        private set
    var proxyTranscodeError by mutableStateOf<String?>(null)
        private set
    var lagSuggestion by mutableStateOf<LagSuggestion?>(null)
        private set
    var activeSeriesGroup by mutableStateOf<SeriesGroup?>(null)
        private set
    var activeSeriesEpisode by mutableStateOf<SeriesEpisodeItem?>(null)
        private set
    var showSeriesEpisodesDrawer by mutableStateOf(false)
        private set

    private var lastObservedRouteKey: String? = null
    private var cachedAllVideos: List<VideoMediaItem> = emptyList()
    private var cachedFavoriteUris: Set<String> = emptySet()
    private var playerBundle: UniversalPlayerFactory.UniversalPlayerBundle? = null
    private var playerInstance: ExoPlayer? = null
    var activePlayer by mutableStateOf<ExoPlayer?>(null)
        private set
    private var activeVideoDecoderName: String? = null
    private var activeAudioDecoderName: String? = null
    private var droppedVideoFramesCount by mutableIntStateOf(0)
    private var tickerJob: Job? = null
    private var artworkJob: Job? = null
    private var proxyTranscodeJob: Job? = null
    private var activeSourceUri: Uri? = null
    private var activeProxyUri: Uri? = null
    private var activeSourceSignature: String? = null
    private var autoSwFallbackUri: String? = null
    private val playbackHealthMonitor = PlaybackHealthMonitor()
    private var noisyReceiver: BroadcastReceiver? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val hwCapabilities by lazy { DeviceCodecCapabilityProbe.probeDeviceCapabilities(appContext) }

    private val analyticsListener = object : AnalyticsListener {
        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            activeVideoDecoderName = decoderName
            android.util.Log.d(
                "GlimpsePlayer",
                "VideoDecoder: $decoderName (init=${initializationDurationMs}ms, mode=$decoderMode)"
            )
            refreshTelemetrySnapshot()
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            activeAudioDecoderName = decoderName
            android.util.Log.d(
                "GlimpsePlayer",
                "AudioDecoder: $decoderName (init=${initializationDurationMs}ms)"
            )
            refreshTelemetrySnapshot()
        }

        override fun onDroppedVideoFrames(
            eventTime: AnalyticsListener.EventTime,
            droppedFrames: Int,
            elapsedMs: Long
        ) {
            droppedVideoFramesCount += droppedFrames
            if (droppedFrames >= 5) {
                android.util.Log.w(
                    "GlimpsePlayer",
                    "DroppedVideoFrames: count=$droppedFrames in ${elapsedMs}ms (decoder=$activeVideoDecoderName)"
                )
            }
            val suggestion = playbackHealthMonitor.recordDroppedFrames(
                count = droppedFrames,
                nowMs = SystemClock.elapsedRealtime()
            )
            if (suggestion != null && !isPlayingSmoothProxy && proxyTranscodeProgress == null) {
                lagSuggestion = suggestion
            }
            if (statsForNerdsEnabled) {
                refreshTelemetrySnapshot()
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            val p = playerInstance
            isPlaying = if (p != null) UniversalPlayerFactory.isPlayerActivelyPlaying(p) else playing
            if (playing && p != null) {
                currentVideo?.let { active ->
                    if (GlimpsePlaybackService.sharedPlayer !== p || !GlimpsePlaybackService.isMusicModeSessionActive) {
                        syncMusicModeForegroundService(active, p)
                    }
                }
            }
            if (!playing) {
                persistCurrentProgress()
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            val p = playerInstance ?: return
            isPlaying = UniversalPlayerFactory.isPlayerActivelyPlaying(p)
        }

        override fun onTracksChanged(tracks: Tracks) {
            refreshTrackChoices(tracks)
            refreshTelemetrySnapshot()
            refreshQualityOptions()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val p = playerInstance ?: return
            isPlaying = UniversalPlayerFactory.isPlayerActivelyPlaying(p)
            if (p.duration > 0L) {
                durationMs = p.duration
            }
            refreshTelemetrySnapshot()
            if (playbackState == Player.STATE_ENDED) {
                if (loopMode == VideoLoopMode.ONE) {
                    p.seekTo(0L)
                    p.playWhenReady = true
                } else {
                    playNext(autoAdvance = true)
                }
            }
        }

        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            val uriKey = currentVideo?.uri?.toString()
            val player = playerInstance
            if (player != null &&
                UniversalPlayerFactory.tryDisableSubtitlesAndRetry("YtVideoPlaybackController", player, error, uriKey)
            ) {
                return
            }
            if (player == null) {
                UniversalPlayerFactory.logPlaybackError("YtVideoPlaybackController", error, uriKey)
            }
            if (uriKey != null &&
                UniversalPlayerFactory.shouldTriggerAutoSoftwareDecoderFallback(
                    currentMode = decoderMode,
                    alreadyAttemptedForItem = autoSwFallbackUri == uriKey
                )
            ) {
                autoSwFallbackUri = uriKey
                setDecoderMode(VideoDecoderMode.SOFTWARE)
            }
        }
    }

    fun getOrCreatePlayer(): ExoPlayer {
        playerInstance?.let { existing ->
            if (activePlayer !== existing) activePlayer = existing
            return existing
        }
        val bundle = UniversalPlayerFactory.createUniversalPlayerBundle(
            context = appContext,
            decoderMode = decoderMode
        )
        bundle.delayProcessor.setAudioSyncOffsetMs(audioSyncOffsetMs)
        val player = bundle.player.apply {
            repeatMode = UniversalPlayerFactory.resolveExoRepeatMode(loopMode)
            addListener(playerListener)
            addAnalyticsListener(analyticsListener)
        }
        playerBundle = bundle
        playerInstance = player
        activePlayer = player
        noisyReceiver = PlayerLifecycleManager.registerNoisyAudioReceiver(appContext) {
            mainHandler.post { playerInstance?.pause() }
        }
        startTicker()
        return player
    }

    fun peekPlayer(): ExoPlayer? = playerInstance

    @Volatile
    private var hasActiveAiDeferralSession: Boolean = false

    fun openVideo(
        video: VideoMediaItem,
        allDeviceVideos: List<VideoMediaItem>,
        originScreen: Screen? = null,
        resumePositionMs: Long? = null
    ) {
        if (!hasActiveAiDeferralSession) {
            hasActiveAiDeferralSession = true
            com.example.photo.engine.ai.AiResourceLifecycleCoordinator.onVideoPlaybackStarted()
        }
        val currentOrigin = originRouteKey
        val candidateOrigin = originScreen?.let { YtOriginRoutePolicy.routeKey(it) }
        if (mode == YtWatchMode.HIDDEN || currentOrigin == null) {
            originRouteKey = candidateOrigin
        }
        lastObservedRouteKey = candidateOrigin ?: lastObservedRouteKey

        val fullPool = if (allDeviceVideos.isNotEmpty()) allDeviceVideos else listOf(video)
        cachedAllVideos = fullPool
        selectedFolderFilterKey = YtOriginRoutePolicy.KEY_ALL
        if (isMusicModeActive) {
            detachMusicModeForegroundService()
        }
        isMusicModeActive = false
        cameFromVideoSource = true
        queue = YtOriginRoutePolicy.buildUpNextQueue(
            allVideos = fullPool,
            currentVideo = video,
            shuffled = isShuffled,
            shuffleSeed = System.currentTimeMillis()
        )
        loadVideoIntoPlayer(video, startPositionMs = resumePositionMs)
        playerInstance?.let {
            it.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            VideoAudioModeController.applyAudioOnlyTrackMode(it, audioOnly = false)
        }
        mode = YtWatchMode.EXPANDED
    }

    fun enterMusicMode() {
        val player = playerInstance ?: getOrCreatePlayer()
        val active = currentVideo ?: return
        cameFromVideoSource = true
        isMusicModeActive = true
        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            true
        )
        player.setHandleAudioBecomingNoisy(true)
        VideoAudioModeController.applyAudioOnlyTrackMode(player, audioOnly = true)
        if (!player.isPlaying) {
            player.playWhenReady = true
            player.play()
        }
        mode = YtWatchMode.MUSIC_ORB
        syncMusicModeForegroundService(active, player)
    }

    fun switchBackToVideoFromMusicOrb() {
        val player = playerInstance
        isMusicModeActive = false
        detachMusicModeForegroundService()
        if (player != null) {
            player.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            VideoAudioModeController.applyAudioOnlyTrackMode(player, audioOnly = false)
        }
        if (currentVideo != null) {
            mode = YtWatchMode.EXPANDED
        } else {
            mode = YtWatchMode.HIDDEN
        }
    }

    private fun syncMusicModeForegroundService(video: VideoMediaItem, player: ExoPlayer) {
        val artistLabel = GlimpseAudioSessionPolicy.resolveArtistSubtitle(
            bucketName = video.bucketName,
            isMusicMode = true
        )
        val durMs = video.durationMs.coerceAtLeast(player.duration.coerceAtLeast(0L))
        GlimpsePlaybackTransportBridge.bind(
            owner = this,
            hasQueueNavigation = { queue.size > 1 },
            onSkipPrevious = {
                if (queue.size > 1) {
                    playPrevious()
                    true
                } else false
            },
            onSkipNext = {
                if (queue.size > 1) {
                    playNext()
                    true
                } else false
            },
            onStopMusicMode = {
                mainHandler.post { closeAndRelease() }
            },
            onOpenActiveSession = {
                val activeVid = currentVideo ?: return@bind false
                if (isMusicModeActive) {
                    mode = YtWatchMode.MUSIC_ORB
                } else if (activeVid != null) {
                    mode = YtWatchMode.EXPANDED
                }
                true
            }
        )
        GlimpsePlaybackService.startWithPlayer(
            context = appContext,
            player = player,
            title = video.filename,
            artist = artistLabel,
            uriString = video.uri.toString(),
            durationMs = durMs
        )
        connectMediaController()
        artworkJob?.cancel()
        artworkJob = controllerScope.launch {
            val extracted = withContext(Dispatchers.IO) {
                val (artFile, artBytes) = MediaSessionMetadataHelper.extractAndCacheArtwork(
                    context = appContext,
                    mediaUri = video.uri
                )
                val artUri = MediaSessionMetadataHelper.resolveContentArtworkUri(appContext, artFile)
                Triple(artFile?.absolutePath, artBytes, artUri)
            }
            if (currentVideo?.uri != video.uri) return@launch
            GlimpsePlaybackService.updateSessionArtwork(
                context = appContext,
                uriString = video.uri.toString(),
                title = video.filename,
                artist = artistLabel,
                artworkBytes = extracted.second,
                artworkUri = extracted.third,
                artworkFilePath = extracted.first,
                durationMs = durMs
            )
        }
    }

    private fun connectMediaController() {
        if (mediaControllerFuture != null || boundMediaController != null) return
        runCatching {
            val token = SessionToken(appContext, ComponentName(appContext, GlimpsePlaybackService::class.java))
            val future = MediaController.Builder(appContext, token).buildAsync()
            mediaControllerFuture = future
            future.addListener(
                {
                    val resolved = runCatching { future.get() }.getOrNull()
                    if (resolved != null && mediaControllerFuture === future) {
                        boundMediaController = resolved
                    } else if (resolved != null) {
                        runCatching { resolved.release() }
                    }
                },
                ContextCompat.getMainExecutor(appContext)
            )
        }
    }

    private fun releaseMediaControllerHandle() {
        mediaControllerFuture?.let { fut ->
            runCatching { MediaController.releaseFuture(fut) }
        }
        mediaControllerFuture = null
        boundMediaController?.let { mc ->
            runCatching { mc.release() }
        }
        boundMediaController = null
    }

    fun attachUiLifecycle(updatedDao: VideoProgressDao? = null) {
        if (updatedDao != null) {
            activeProgressDao = updatedDao
        }
        playerInstance?.let { p ->
            if (activePlayer !== p) activePlayer = p
            isPlaying = UniversalPlayerFactory.isPlayerActivelyPlaying(p)
            positionMs = p.currentPosition.coerceAtLeast(0L)
            if (p.duration > 0L) durationMs = p.duration
        }
        if (isMusicModeActive && currentVideo != null) {
            connectMediaController()
        }
    }

    fun detachUiLifecycle() {
        persistCurrentProgress()
        if (GlimpseAudioSessionPolicy.shouldKeepBackgroundAudioService(
                isMusicModeActive = isMusicModeActive,
                isAudioOnlyMode = false,
                hasActiveMedia = currentVideo != null
            )
        ) {
            GlimpsePlaybackService.transferPlayerOwnershipToService()
            releaseMediaControllerHandle()
            return
        }
        closeAndRelease()
    }

    private fun detachMusicModeForegroundService() {
        artworkJob?.cancel()
        artworkJob = null
        releaseMediaControllerHandle()
        GlimpsePlaybackTransportBridge.unbindIfOwnedBy(this)
        if (GlimpsePlaybackService.sharedPlayer === playerInstance || GlimpsePlaybackTransportBridge.ownerToken == null) {
            GlimpsePlaybackService.stopService(appContext)
        }
    }

    fun selectFolderFilter(
        filterKey: String,
        allDeviceVideos: List<VideoMediaItem>,
        favoriteVideoUris: Set<String>
    ) {
        selectedFolderFilterKey = filterKey
        cachedFavoriteUris = favoriteVideoUris
        val active = currentVideo ?: return
        val filteredPool = YtOriginRoutePolicy.filterVideosByFolderChip(
            allVideos = allDeviceVideos,
            filterKey = filterKey,
            favoriteVideoUris = favoriteVideoUris
        )
        queue = YtOriginRoutePolicy.buildUpNextQueue(
            allVideos = filteredPool,
            currentVideo = active,
            shuffled = isShuffled,
            shuffleSeed = System.currentTimeMillis()
        )
    }

    fun syncAvailableVideos(
        allDeviceVideos: List<VideoMediaItem>,
        favoriteVideoUris: Set<String>? = null
    ) {
        val resolvedFavs = favoriteVideoUris?.also { cachedFavoriteUris = it } ?: cachedFavoriteUris
        if (allDeviceVideos.isNotEmpty()) {
            cachedAllVideos = allDeviceVideos
        }
        if (mode == YtWatchMode.HIDDEN) return
        val active = currentVideo ?: return
        val activeUriStr = active.uri.toString()
        val updatedActive = allDeviceVideos.firstOrNull { it.uri.toString() == activeUriStr }
        if (updatedActive != null) {
            currentVideo = updatedActive
        }
        refreshSeriesState(updatedActive ?: active)
        val pool = YtOriginRoutePolicy.filterVideosByFolderChip(
            allVideos = allDeviceVideos.filter { item -> !item.filePath.isBlank() || item.uri != Uri.EMPTY },
            filterKey = selectedFolderFilterKey,
            favoriteVideoUris = resolvedFavs
        )
        val currentMap = pool.associateBy { it.uri.toString() }
        val existingKept = queue.mapNotNull { currentMap[it.uri.toString()] }
        val newOnes = pool.filter { item -> existingKept.none { it.uri.toString() == item.uri.toString() } }
            .sortedByDescending { it.dateAdded }
        queue = if (existingKept.isEmpty()) {
            YtOriginRoutePolicy.buildUpNextQueue(pool, active, isShuffled)
        } else {
            existingKept + newOnes
        }
    }

    fun selectQueueVideo(video: VideoMediaItem) {
        if (queue.none { it.uri.toString() == video.uri.toString() }) {
            queue = listOf(video) + queue
        }
        loadVideoIntoPlayer(video, startPositionMs = 0L)
        if (mode == YtWatchMode.HIDDEN) {
            mode = YtWatchMode.EXPANDED
        }
    }

    fun minimizeToMiniWindow() {
        if (mode == YtWatchMode.EXPANDED && currentVideo != null) {
            mode = YtWatchMode.MINI_WINDOW
        }
    }

    fun expandFromMiniWindow() {
        if (currentVideo != null) {
            mode = YtWatchMode.EXPANDED
        }
    }

    fun togglePlayPause() {
        val player = playerInstance ?: return
        isPlaying = UniversalPlayerFactory.togglePlayPauseDirect(player)
    }

    fun pauseForPipDismiss() {
        val player = playerInstance ?: return
        if (!isMusicModeActive) {
            player.pause()
            isPlaying = false
        }
    }

    fun seekTo(ms: Long) {
        val player = playerInstance ?: return
        val dur = player.duration.takeIf { it > 0L } ?: durationMs
        val clamped = if (dur > 0L) ms.coerceIn(0L, dur) else ms.coerceAtLeast(0L)
        player.seekTo(clamped)
        positionMs = clamped
    }

    fun openSeriesEpisodesDrawer() {
        refreshSeriesState(currentVideo)
        if (activeSeriesGroup != null) {
            showSeriesEpisodesDrawer = true
        }
    }

    fun dismissSeriesEpisodesDrawer() {
        showSeriesEpisodesDrawer = false
    }

    fun selectSeriesEpisode(episode: SeriesEpisodeItem) {
        showSeriesEpisodesDrawer = false
        selectQueueVideo(episode.video)
    }

    private var embeddedSeriesMetadata: Map<String, String> = emptyMap()
    private var seriesMetadataJob: Job? = null

    private fun refreshSeriesState(active: VideoMediaItem? = currentVideo) {
        val target = active ?: run {
            activeSeriesGroup = null
            activeSeriesEpisode = null
            return
        }
        val pool = (cachedAllVideos + queue + target).distinctBy { it.uri.toString() }
        val group = SeriesEpisodeIndexer.buildSeriesForVideo(target, pool, embeddedSeriesMetadata)
        activeSeriesGroup = group
        activeSeriesEpisode = group?.findEpisode(target.uri.toString())
        if (group == null) {
            showSeriesEpisodesDrawer = false
        }
        seriesMetadataJob?.cancel()
        seriesMetadataJob = controllerScope.launch {
            val loaded = SeriesEpisodeIndexer.extractEmbeddedTitlesForAnonymousEpisodes(appContext, pool)
            if (loaded.isNotEmpty() && loaded != embeddedSeriesMetadata) {
                embeddedSeriesMetadata = loaded
                val cur = currentVideo ?: return@launch
                val refreshed = SeriesEpisodeIndexer.buildSeriesForVideo(cur, pool, loaded)
                activeSeriesGroup = refreshed
                activeSeriesEpisode = refreshed?.findEpisode(cur.uri.toString())
            }
        }
    }

    fun playNext(autoAdvance: Boolean = false) {
        val activeUri = currentVideo?.uri?.toString()
        val nextSeriesEp = activeUri?.let { activeSeriesGroup?.nextEpisodeAfter(it) }
        if (nextSeriesEp != null) {
            if (queue.none { it.uri.toString() == nextSeriesEp.video.uri.toString() }) {
                queue = listOf(nextSeriesEp.video) + queue
            }
            loadVideoIntoPlayer(nextSeriesEp.video, startPositionMs = 0L)
            return
        }
        if (queue.isEmpty()) return
        val idx = queue.indexOfFirst { it.uri.toString() == activeUri }
        val nextIdx = if (idx < 0) 0 else if (idx + 1 < queue.size) idx + 1 else 0
        if (autoAdvance && queue.size == 1 && idx == 0 && loopMode == VideoLoopMode.OFF) {
            playerInstance?.pause()
            playerInstance?.seekTo(0L)
            positionMs = 0L
            return
        }
        loadVideoIntoPlayer(queue[nextIdx], startPositionMs = 0L)
    }

    fun playPrevious() {
        val player = playerInstance
        if (player != null && player.currentPosition > 3_500L) {
            player.seekTo(0L)
            positionMs = 0L
            return
        }
        val activeUri = currentVideo?.uri?.toString()
        val prevSeriesEp = activeUri?.let { activeSeriesGroup?.previousEpisodeBefore(it) }
        if (prevSeriesEp != null) {
            if (queue.none { it.uri.toString() == prevSeriesEp.video.uri.toString() }) {
                queue = listOf(prevSeriesEp.video) + queue
            }
            loadVideoIntoPlayer(prevSeriesEp.video, startPositionMs = 0L)
            return
        }
        if (queue.isEmpty()) return
        val idx = queue.indexOfFirst { it.uri.toString() == activeUri }
        val prevIdx = if (idx < 0) queue.lastIndex else if (idx - 1 >= 0) idx - 1 else queue.lastIndex
        loadVideoIntoPlayer(queue[prevIdx], startPositionMs = 0L)
    }

    fun toggleShuffle(
        allDeviceVideos: List<VideoMediaItem>,
        favoriteVideoUris: Set<String> = emptySet()
    ) {
        isShuffled = !isShuffled
        val active = currentVideo ?: return
        val filteredPool = YtOriginRoutePolicy.filterVideosByFolderChip(
            allVideos = if (allDeviceVideos.isNotEmpty()) allDeviceVideos else queue,
            filterKey = selectedFolderFilterKey,
            favoriteVideoUris = favoriteVideoUris
        )
        queue = YtOriginRoutePolicy.buildUpNextQueue(
            allVideos = filteredPool,
            currentVideo = active,
            shuffled = isShuffled,
            shuffleSeed = System.currentTimeMillis()
        )
    }

    fun refreshTrackChoices(tracks: Tracks? = playerInstance?.currentTracks) {
        if (tracks == null) {
            audioTracks = emptyList()
            subtitleTracks = emptyList()
            return
        }
        audioTracks = UniversalPlayerFactory.extractTracksByType(tracks, C.TRACK_TYPE_AUDIO)
        subtitleTracks = UniversalPlayerFactory.extractTracksByType(tracks, C.TRACK_TYPE_TEXT)
    }

    fun selectAudioTrack(choice: MediaTrackChoice) {
        val player = playerInstance ?: return
        UniversalPlayerFactory.selectTrack(player, C.TRACK_TYPE_AUDIO, choice)
        refreshTrackChoices(player.currentTracks)
    }

    fun selectSubtitleTrack(choice: MediaTrackChoice) {
        val player = playerInstance ?: return
        UniversalPlayerFactory.selectTrack(player, C.TRACK_TYPE_TEXT, choice)
        refreshTrackChoices(player.currentTracks)
    }

    fun disableSubtitles() {
        val player = playerInstance ?: return
        UniversalPlayerFactory.disableTrackType(player, C.TRACK_TYPE_TEXT, disabled = true)
        externalSubtitleUri = null
        externalSubtitleName = null
        refreshTrackChoices(player.currentTracks)
    }

    fun attachExternalSubtitle(uri: Uri, filename: String) {
        externalSubtitleUri = uri
        externalSubtitleName = filename
        val active = currentVideo ?: return
        val player = playerInstance ?: getOrCreatePlayer()
        val pos = player.currentPosition.coerceAtLeast(0L)
        val shouldPlay = player.playWhenReady || player.isPlaying
        val item = UniversalPlayerFactory.buildMediaItemWithSubtitle(
            uri = active.uri,
            title = active.filename,
            subtitleUri = uri,
            subtitleName = filename
        )
        player.setMediaItem(item)
        UniversalPlayerFactory.disableTrackType(player, C.TRACK_TYPE_TEXT, disabled = false)
        if (pos > 0L) player.seekTo(pos)
        player.prepare()
        player.playWhenReady = shouldPlay
    }

    @JvmName("applyAudioSyncOffsetMs")
    fun setAudioSyncOffsetMs(rawOffsetMs: Long) {
        val next = UniversalPlayerFactory.quantizeAudioSyncOffsetMs(rawOffsetMs)
        audioSyncOffsetMs = next
        playerBundle?.delayProcessor?.setAudioSyncOffsetMs(next)
    }

    fun resetAudioSyncOffset() {
        setAudioSyncOffsetMs(0L)
    }

    fun toggleStatsForNerds() {
        statsForNerdsEnabled = !statsForNerdsEnabled
        if (statsForNerdsEnabled) {
            refreshTelemetrySnapshot()
        }
    }

    fun refreshTelemetrySnapshot() {
        val p = playerInstance
        val buffered = if (p != null) (p.bufferedPosition - p.currentPosition).coerceAtLeast(0L) else 0L
        telemetrySnapshot = DeviceCodecCapabilityProbe.buildTelemetrySnapshot(
            tracks = p?.currentTracks,
            decoderMode = decoderMode,
            videoDecoderName = activeVideoDecoderName,
            audioDecoderName = activeAudioDecoderName,
            droppedFrames = droppedVideoFramesCount,
            bufferedMs = buffered,
            hwCapabilities = hwCapabilities
        )
    }

    fun refreshQualityOptions() {
        val active = currentVideo
        val p = playerInstance
        val fmt = p?.videoFormat
        val nativeW = (active?.width ?: 0).takeIf { it > 0 } ?: (fmt?.width ?: 0)
        val nativeH = (active?.height ?: 0).takeIf { it > 0 } ?: (fmt?.height ?: 0)
        val trackEdges = p?.currentTracks?.let { VideoQualityController.extractVideoTrackShortEdges(it) }.orEmpty()
        val isAdaptive = VideoQualityEngine.isMultiRenditionAdaptiveStream(p, activeSourceUri ?: active?.uri)
        isAdaptiveStreamPlayback = isAdaptive

        val sig = activeSourceSignature ?: active?.let {
            VideoQualityEngine.buildMediaSignature(it.id, it.uri, it.sizeBytes, it.dateAdded)
        }.orEmpty()
        val choices = VideoQualityEngine.availableChoicesForVideo(
            nativeWidthPx = nativeW,
            nativeHeightPx = nativeH,
            availableTrackShortEdges = trackEdges,
            isAdaptiveStream = isAdaptive
        )
        activeQualityEntries = VideoQualityEngine.buildQualityEntries(
            choices = choices,
            isAdaptiveStream = isAdaptive,
            mediaSignature = sig,
            proxyCacheDirectory = VideoQualityEngine.proxyCacheDir(appContext)
        )

        val effectiveH = when {
            isPlayingSmoothProxy && selectedQualityChoice.targetHeight != null -> selectedQualityChoice.targetHeight!!
            nativeW > 0 && nativeH > 0 -> minOf(nativeW, nativeH)
            trackEdges.isNotEmpty() -> trackEdges.maxOrNull() ?: 0
            else -> 0
        }
        val fps = fmt?.frameRate?.takeIf { it in 10f..240f } ?: 30f
        playbackHealthMonitor.updateSessionSpecs(
            effectiveHeightPx = effectiveH,
            sourceFps = fps,
            isProxyActive = isPlayingSmoothProxy
        )
    }

    fun selectVideoQuality(choice: WatchQualityChoice) {
        val active = currentVideo ?: return
        val player = playerInstance ?: getOrCreatePlayer()
        proxyTranscodeError = null

        if (isAdaptiveStreamPlayback) {
            selectedQualityChoice = choice
            VideoQualityEngine.applyAdaptiveTrackQuality(player, choice, playerBundle?.trackSelector)
            lagSuggestion = null
            refreshQualityOptions()
            return
        }

        val sourceUri = activeSourceUri ?: active.uri
        if (choice == WatchQualityChoice.AUTO || choice == WatchQualityChoice.ORIGINAL) {
            proxyTranscodeJob?.cancel()
            proxyTranscodeJob = null
            proxyTranscodeProgress = null
            proxyTranscodingTargetLabel = null
            if (isPlayingSmoothProxy) {
                swapPlaybackMediaUri(sourceUri, active)
            }
            selectedQualityChoice = choice
            isPlayingSmoothProxy = false
            activeProxyUri = null
            refreshQualityOptions()
            return
        }

        val targetHeight = choice.targetHeight ?: return
        val sig = activeSourceSignature ?: VideoQualityEngine.buildMediaSignature(
            active.id, sourceUri, active.sizeBytes, active.dateAdded
        )
        proxyTranscodeJob?.cancel()
        proxyTranscodeJob = controllerScope.launch {
            try {
                proxyTranscodingTargetLabel = choice.shortLabel
                proxyTranscodeProgress = 0.02f
                val result = VideoQualityEngine.getOrCreateSmoothProxy(
                    context = appContext,
                    sourceUri = sourceUri,
                    mediaSignature = sig,
                    targetHeight = targetHeight,
                    onProgress = { progress ->
                        proxyTranscodeProgress = progress
                    }
                )
                if (activeSourceUri != sourceUri && currentVideo?.uri != sourceUri) return@launch
                result.onSuccess { proxyFile ->
                    val proxyUri = Uri.fromFile(proxyFile)
                    swapPlaybackMediaUri(proxyUri, active)
                    activeProxyUri = proxyUri
                    isPlayingSmoothProxy = true
                    selectedQualityChoice = choice
                    lagSuggestion = null
                    playbackHealthMonitor.updateSessionSpecs(
                        effectiveHeightPx = targetHeight,
                        sourceFps = playerInstance?.videoFormat?.frameRate ?: 30f,
                        isProxyActive = true
                    )
                    refreshQualityOptions()
                }.onFailure { err ->
                    if (err !is CancellationException) {
                        proxyTranscodeError = "Could not create smooth ${choice.shortLabel} proxy; playing original"
                    }
                }
            } finally {
                proxyTranscodeProgress = null
                proxyTranscodingTargetLabel = null
            }
        }
    }

    fun cancelProxyTranscode() {
        proxyTranscodeJob?.cancel()
        proxyTranscodeJob = null
        proxyTranscodeProgress = null
        proxyTranscodingTargetLabel = null
    }

    fun acceptLagSuggestionTo720p() {
        lagSuggestion = null
        val target = activeQualityEntries.firstOrNull { it.choice == WatchQualityChoice.HD_720 }?.choice
            ?: activeQualityEntries.lastOrNull { (it.choice.targetHeight ?: Int.MAX_VALUE) <= 720 }?.choice
            ?: WatchQualityChoice.HD_720
        selectVideoQuality(target)
    }

    fun dismissLagSuggestion() {
        playbackHealthMonitor.dismissSuggestion(activeSourceSignature)
        lagSuggestion = null
    }

    private fun swapPlaybackMediaUri(targetUri: Uri, video: VideoMediaItem) {
        val player = playerInstance ?: getOrCreatePlayer()
        val pos = player.currentPosition.coerceAtLeast(0L)
        val shouldPlay = player.playWhenReady || isPlaying
        val item = UniversalPlayerFactory.buildMediaItemWithSubtitle(
            uri = targetUri,
            title = video.filename,
            subtitleUri = externalSubtitleUri,
            subtitleName = externalSubtitleName
        )
        player.setMediaItem(item)
        if (isMusicModeActive) {
            VideoAudioModeController.applyAudioOnlyTrackMode(player, audioOnly = true)
        }
        if (pos > 0L) player.seekTo(pos)
        player.prepare()
        player.playWhenReady = shouldPlay
    }

    @JvmName("applyDecoderMode")
    fun setDecoderMode(newMode: VideoDecoderMode) {
        if (decoderMode == newMode) return
        decoderMode = newMode
        val active = currentVideo ?: return
        val oldPlayer = playerInstance
        val pos = (oldPlayer?.currentPosition ?: positionMs).coerceAtLeast(0L)
        val shouldPlay = oldPlayer?.playWhenReady == true || isPlaying
        val savedSpeed = runCatching { oldPlayer?.playbackParameters?.speed ?: 1f }.getOrDefault(1f)
        runCatching {
            oldPlayer?.removeListener(playerListener)
            oldPlayer?.removeAnalyticsListener(analyticsListener)
            oldPlayer?.stop()
            oldPlayer?.release()
        }
        playerInstance = null
        activePlayer = null
        playerBundle = null
        activeVideoDecoderName = null
        activeAudioDecoderName = null
        droppedVideoFramesCount = 0
        val freshPlayer = getOrCreatePlayer()
        val playbackUri = activeProxyUri ?: activeSourceUri ?: active.uri
        val item = UniversalPlayerFactory.buildMediaItemWithSubtitle(
            uri = playbackUri,
            title = active.filename,
            subtitleUri = externalSubtitleUri,
            subtitleName = externalSubtitleName
        )
        freshPlayer.repeatMode = UniversalPlayerFactory.resolveExoRepeatMode(loopMode)
        freshPlayer.setPlaybackSpeed(savedSpeed)
        freshPlayer.setMediaItem(item, pos)
        if (isMusicModeActive) {
            VideoAudioModeController.applyAudioOnlyTrackMode(freshPlayer, audioOnly = true)
            syncMusicModeForegroundService(active, freshPlayer)
        }
        freshPlayer.prepare()
        freshPlayer.playWhenReady = shouldPlay
        isPlaying = shouldPlay
        positionMs = pos
        refreshTelemetrySnapshot()
    }

    fun openNetworkStream(
        streamUrl: String,
        originScreen: Screen? = null
    ) {
        val trimmed = streamUrl.trim()
        if (!UniversalPlayerFactory.isValidNetworkStreamUrl(trimmed)) return
        val uri = Uri.parse(trimmed)
        val name = uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: trimmed.substringAfter("://").substringBefore('/')
        val streamItem = VideoMediaItem(
            id = -(System.currentTimeMillis() and 0x7FFFFFFFL),
            uri = uri,
            filePath = trimmed,
            filename = name.ifBlank { "Network Stream" },
            durationMs = 0L,
            sizeBytes = 0L,
            width = 1920,
            height = 1080,
            dateAdded = System.currentTimeMillis(),
            bucketName = "Network Stream",
            bucketId = "network_stream"
        )
        openVideo(streamItem, listOf(streamItem), originScreen = originScreen, resumePositionMs = 0L)
    }

    fun setLoopMode(newMode: VideoLoopMode): VideoLoopMode {
        loopMode = newMode
        playerInstance?.repeatMode = UniversalPlayerFactory.resolveExoRepeatMode(newMode)
        return newMode
    }

    fun cycleLoopMode(): VideoLoopMode = setLoopMode(loopMode.next())

    fun toggleLoop() {
        setLoopMode(if (loopMode == VideoLoopMode.OFF) VideoLoopMode.ONE else VideoLoopMode.OFF)
    }

    fun seekToPosition(targetMs: Long) {
        val clamped = targetMs.coerceAtLeast(0L)
        playerInstance?.seekTo(clamped)
        positionMs = clamped
    }

    fun updateCorner(corner: YtVideoCorner) {
        miniCorner = corner
    }

    /**
     * Enforces the Exact Origin-Screen Back-Navigation Persistence Rule:
     * keeps mini-window alive across forward/lateral navigation, and auto-closes & releases
     * when returning back onto the exact [originRouteKey] from another route.
     */
    fun onNavigationScreenChanged(currentScreen: Screen) {
        val currentKey = YtOriginRoutePolicy.routeKey(currentScreen)
        val prevKey = lastObservedRouteKey
        lastObservedRouteKey = currentKey
        if (YtOriginRoutePolicy.shouldAutoDismissOnScreenChange(mode, originRouteKey, prevKey, currentKey)) {
            closeAndRelease()
        }
    }

    fun handoffPositionForFullscreen(): Long {
        val pos = playerInstance?.currentPosition?.coerceAtLeast(0L) ?: positionMs
        closeAndRelease()
        return pos
    }

    fun closeAndRelease() {
        if (hasActiveAiDeferralSession) {
            hasActiveAiDeferralSession = false
            com.example.photo.engine.ai.AiResourceLifecycleCoordinator.onVideoPlaybackStopped()
        }
        persistCurrentProgress()
        tickerJob?.cancel()
        tickerJob = null
        if (isMusicModeActive || GlimpsePlaybackService.sharedPlayer === playerInstance) {
            detachMusicModeForegroundService()
        } else {
            artworkJob?.cancel()
            artworkJob = null
            GlimpsePlaybackTransportBridge.unbindIfOwnedBy(this)
        }
        seriesMetadataJob?.cancel()
        seriesMetadataJob = null
        embeddedSeriesMetadata = emptyMap()
        proxyTranscodeJob?.cancel()
        proxyTranscodeJob = null
        proxyTranscodeProgress = null
        proxyTranscodingTargetLabel = null
        proxyTranscodeError = null
        lagSuggestion = null
        playbackHealthMonitor.clearCurrentSamples()
        isPlayingSmoothProxy = false
        selectedQualityChoice = WatchQualityChoice.AUTO
        activeQualityEntries = emptyList()
        isAdaptiveStreamPlayback = false
        activeSourceUri = null
        activeProxyUri = null
        activeSourceSignature = null
        activeSeriesGroup = null
        activeSeriesEpisode = null
        showSeriesEpisodesDrawer = false
        runCatching { noisyReceiver?.let { appContext.unregisterReceiver(it) } }
        noisyReceiver = null
        runCatching {
            playerInstance?.removeListener(playerListener)
            playerInstance?.removeAnalyticsListener(analyticsListener)
            playerInstance?.stop()
            playerInstance?.release()
        }
        playerInstance = null
        activePlayer = null
        playerBundle = null
        activeVideoDecoderName = null
        activeAudioDecoderName = null
        droppedVideoFramesCount = 0
        audioSyncOffsetMs = 0L
        telemetrySnapshot = StreamPlaybackTelemetry()
        mode = YtWatchMode.HIDDEN
        currentVideo = null
        queue = emptyList()
        selectedFolderFilterKey = YtOriginRoutePolicy.KEY_ALL
        isPlaying = false
        isMusicModeActive = false
        cameFromVideoSource = false
        positionMs = 0L
        durationMs = 0L
        originRouteKey = null
    }

    private fun loadVideoIntoPlayer(video: VideoMediaItem, startPositionMs: Long?) {
        persistCurrentProgress()
        proxyTranscodeJob?.cancel()
        proxyTranscodeJob = null
        proxyTranscodeProgress = null
        proxyTranscodingTargetLabel = null
        proxyTranscodeError = null
        isPlayingSmoothProxy = false
        selectedQualityChoice = WatchQualityChoice.AUTO
        activeSourceUri = video.uri
        activeProxyUri = null
        val sig = VideoQualityEngine.buildMediaSignature(
            mediaId = video.id,
            sourceUri = video.uri,
            fileSizeBytes = video.sizeBytes,
            dateModifiedSec = video.dateAdded
        )
        activeSourceSignature = sig
        val shortEdge = if (video.width > 0 && video.height > 0) minOf(video.width, video.height) else 0
        val actualFps = playerInstance?.videoFormat?.frameRate?.takeIf { it > 0f } ?: 30f
        lagSuggestion = playbackHealthMonitor.startSession(
            mediaKey = sig,
            effectiveHeightPx = shortEdge,
            sourceFps = actualFps,
            isProxyActive = false
        )
        currentVideo = video
        externalSubtitleUri = null
        externalSubtitleName = null
        audioTracks = emptyList()
        subtitleTracks = emptyList()
        activeVideoDecoderName = null
        activeAudioDecoderName = null
        droppedVideoFramesCount = 0
        durationMs = video.durationMs.coerceAtLeast(0L)
        positionMs = startPositionMs?.coerceAtLeast(0L) ?: 0L
        val player = getOrCreatePlayer()
        val item = if (isMusicModeActive) {
            MediaSessionMetadataHelper.buildRichMediaItem(
                uri = video.uri,
                title = video.filename,
                artist = GlimpseAudioSessionPolicy.resolveArtistSubtitle(video.bucketName, isMusicMode = true),
                durationMs = video.durationMs.takeIf { it > 0L }
            )
        } else {
            UniversalPlayerFactory.buildMediaItemWithSubtitle(
                uri = video.uri,
                title = video.filename
            )
        }
        player.setMediaItem(item)
        if (isMusicModeActive) {
            VideoAudioModeController.applyAudioOnlyTrackMode(player, audioOnly = true)
        }
        if ((startPositionMs ?: 0L) > 0L) {
            player.seekTo(startPositionMs!!)
        }
        player.prepare()
        player.playWhenReady = true
        refreshQualityOptions()
        refreshSeriesState(video)
        if (isMusicModeActive) {
            syncMusicModeForegroundService(video, player)
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = controllerScope.launch {
            while (isActive) {
                val p = playerInstance
                if (p != null && mode != YtWatchMode.HIDDEN) {
                    val cur = p.currentPosition.coerceAtLeast(0L)
                    val dur = p.duration.takeIf { it > 0L } ?: durationMs
                    positionMs = cur
                    if (dur > 0L) durationMs = dur
                    isPlaying = p.isPlaying
                    if (statsForNerdsEnabled) {
                        refreshTelemetrySnapshot()
                    }
                }
                delay(if (p?.isPlaying == true) 400L else 600L)
            }
        }
    }

    private fun persistCurrentProgress() {
        val dao = activeProgressDao ?: return
        val vid = currentVideo ?: return
        val p = playerInstance ?: return
        val pos = p.currentPosition.coerceAtLeast(0L)
        val dur = p.duration.takeIf { it > 0L } ?: vid.durationMs
        if (dur > 0L) {
            dao.saveProgressAsync(vid.uri.toString(), pos, dur)
        }
    }
}

/**
 * Process-scoped holder keeping an active Music Mode [YtVideoPlaybackController] session alive
 * when `MainActivity` is destroyed or swiped away from Recents, and reattaching UI cleanly on reopen.
 */
object GlimpseMusicSessionHost {
    @Volatile
    private var activeController: YtVideoPlaybackController? = null

    fun obtainController(
        context: Context,
        fallbackScope: CoroutineScope,
        videoProgressDao: VideoProgressDao? = null
    ): YtVideoPlaybackController {
        val existing = activeController
        if (existing != null) {
            existing.attachUiLifecycle(videoProgressDao)
            return existing
        }
        return YtVideoPlaybackController(
            appContext = context.applicationContext,
            scope = fallbackScope,
            videoProgressDao = videoProgressDao
        ).also { created ->
            activeController = created
        }
    }

    internal fun clearIfMatches(controller: YtVideoPlaybackController) {
        if (activeController === controller) {
            activeController = null
        }
    }
}
