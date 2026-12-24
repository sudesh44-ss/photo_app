package com.example.photo.engine.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionResult
import com.example.photo.MainActivity
import com.example.photo.R
import com.example.photo.widget.NanoMusicWidgetUpdater
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import java.util.concurrent.CopyOnWriteArraySet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full Media3 [MediaSessionService] & `MediaBrowserService`-discoverable playback engine
 * supporting:
 * - Quick Settings, Lockscreen, and OEM media switcher `MediaStyle` notifications + rich artwork.
 * - Cold-start playback resumption (`onPlaybackResumption` + `MediaButtonReceiver`).
 * - Instant background Audio-Only toggle & source cycling from `NanoMusicGlanceWidget`.
 */
@OptIn(UnstableApi::class)
class GlimpsePlaybackService : MediaSessionService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaSession: MediaSession? = null
    private var attachedListenerPlayer: Player? = null
    private var hasPromotedForeground: Boolean = false
    private var lastSyncedArtworkUri: String? = null

    private val playerSyncListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val player = mediaSession?.player ?: return
            syncPlayerToNanoStore(player, explicitPlaying = isPlaying)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = mediaSession?.player ?: return
            syncPlayerToNanoStore(player, explicitPlaying = player.isPlaying)
        }

        override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) {
            val player = mediaSession?.player ?: return
            syncPlayerToNanoStore(player, explicitPlaying = player.isPlaying)
        }

        override fun onMediaMetadataChanged(mediaMetadata: androidx.media3.common.MediaMetadata) {
            val player = mediaSession?.player ?: return
            syncPlayerToNanoStore(player, explicitPlaying = player.isPlaying)
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeServiceRef = this
        ensureChannel()
        setMediaNotificationProvider(
            GlimpseMediaNotificationProvider(
                context = this,
                channelId = CHANNEL_ID,
                notificationId = MEDIA_NOTIFICATION_ID
            )
        )

        val player = sharedPlayer ?: UniversalPlayerFactory.createUniversalPlayer(this).also {
            sharedPlayer = it
            ownsPlayer = true
        }
        player.setWakeMode(C.WAKE_MODE_LOCAL)
        val wrappedPlayer = GlimpseSessionPlayerWrapper(player)
        attachListener(player)

        val session = MediaSession.Builder(this, wrappedPlayer)
            .setId(SESSION_ID)
            .setSessionActivity(buildOpenPlayerPendingIntent(this))
            .setCallback(GlimpseSessionCallback())
            .build()
        val initialLiked = NanoPlaybackStateStore.loadSnapshot(this).isLiked
        session.setCustomLayout(
            listOf(
                GlimpseMediaNotificationProvider.buildToggleLikeCommandButton(initialLiked),
                GlimpseMediaNotificationProvider.buildStopMusicCommandButton()
            )
        )
        mediaSession = session
        addSession(session)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        val action = intent?.action
        if (action == GlimpseAudioSessionPolicy.ACTION_STOP_MUSIC_MODE) {
            GlimpsePlaybackTransportBridge.onStopMusicMode?.invoke()
            stopService(this)
            return START_NOT_STICKY
        }

        val titleHint = intent?.getStringExtra(EXTRA_MEDIA_TITLE)
        if (!hasPromotedForeground) {
            promoteForegroundImmediately(titleHint ?: NanoPlaybackStateStore.loadSnapshot(this).title)
        }

        val activeShared = sharedPlayer
        val currentSession = mediaSession
        if (activeShared != null && currentSession != null) {
            val currentWrapped = currentSession.player as? GlimpseSessionPlayerWrapper
            if (currentWrapped == null || currentWrapped.unwrapDelegate() !== activeShared) {
                runCatching {
                    attachListener(activeShared)
                    currentSession.player = GlimpseSessionPlayerWrapper(activeShared)
                }
            }
            pendingMetadataOverride?.let { (uriKey, meta) ->
                (currentSession.player as? GlimpseSessionPlayerWrapper)?.setEnrichedMetadata(uriKey, meta)
            }
            val isLikedNow = NanoPlaybackStateStore.loadSnapshot(this).isLiked
            currentSession.setCustomLayout(
                listOf(
                    GlimpseMediaNotificationProvider.buildToggleLikeCommandButton(isLikedNow),
                    GlimpseMediaNotificationProvider.buildStopMusicCommandButton()
                )
            )
        }

        when (action) {
            ACTION_WIDGET_TOGGLE_PLAY -> handleWidgetTogglePlay()
            ACTION_WIDGET_PREV -> handleWidgetSkipPrevious()
            ACTION_WIDGET_NEXT -> handleWidgetSkipNext()
            ACTION_WIDGET_TOGGLE_LIKE -> handleWidgetToggleLike()
            ACTION_WIDGET_CYCLE_SOURCE -> handleWidgetCycleSource()
        }

        val result = super.onStartCommand(intent, flags, startId)
        return if (isMusicModeSessionActive) START_STICKY else result
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val session = mediaSession
        val player = session?.player
        val isPlayingNow = player?.isPlaying == true || player?.playWhenReady == true
        if (GlimpseAudioSessionPolicy.shouldKeepServiceOnTaskRemoved(
                isMusicModeActive = isMusicModeSessionActive,
                isAudioOnlyMode = isMusicModeSessionActive,
                isPlaying = isPlayingNow
            ) && session != null
        ) {
            runCatching { onUpdateNotification(session, true) }
            return
        }
        runCatching { player?.pause() }
        stopSelf()
    }

    override fun onDestroy() {
        if (activeServiceRef === this) {
            activeServiceRef = null
        }
        serviceScope.cancel()
        runCatching { attachedListenerPlayer?.removeListener(playerSyncListener) }
        attachedListenerPlayer = null
        mediaSession?.run {
            val delegate = (player as? GlimpseSessionPlayerWrapper)?.unwrapDelegate() ?: player
            if (ownsPlayer) {
                delegate.release()
                sharedPlayer = null
                ownsPlayer = false
            }
            release()
            mediaSession = null
        }
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        hasPromotedForeground = false
        NanoPlaybackStateStore.updatePlaybackState(this, isPlaying = false)
        NanoMusicWidgetUpdater.requestUpdate(this)
        super.onDestroy()
    }

    private fun unwrapExoPlayer(player: Player): ExoPlayer? {
        val raw = (player as? GlimpseSessionPlayerWrapper)?.unwrapDelegate() ?: player
        return raw as? ExoPlayer
    }

    private fun attachListener(player: Player) {
        if (attachedListenerPlayer === player) return
        runCatching { attachedListenerPlayer?.removeListener(playerSyncListener) }
        attachedListenerPlayer = player
        player.addListener(playerSyncListener)
    }

    private fun syncPlayerToNanoStore(player: Player, explicitPlaying: Boolean) {
        val currentItem = player.currentMediaItem
        val meta = currentItem?.mediaMetadata
        val uriStr = currentItem?.localConfiguration?.uri?.toString()
            ?: currentItem?.mediaId
            ?: ""
        val title = meta?.title?.toString()?.takeIf { it.isNotBlank() }
        val artist = meta?.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Glimpse Media"
        val dur = player.duration.coerceAtLeast(0L)
        val pos = player.currentPosition.coerceAtLeast(0L)

        if (uriStr.isNotBlank() && title != null) {
            NanoPlaybackStateStore.updateActiveTrack(
                context = this,
                uriString = uriStr,
                title = title,
                artist = artist,
                durationMs = dur,
                positionMs = pos,
                isPlaying = explicitPlaying
            )
            val missingArtwork = lastSyncedArtworkUri != uriStr ||
                NanoPlaybackStateStore.loadSnapshot(this).artworkFilePath.isNullOrBlank()
            if (missingArtwork && (meta?.artworkData == null || meta.artworkData!!.isEmpty())) {
                lastSyncedArtworkUri = uriStr
                val mediaUri = currentItem?.localConfiguration?.uri
                if (mediaUri != null) {
                    serviceScope.launch {
                        val (artFile, artBytes) = withContext(Dispatchers.IO) {
                            MediaSessionMetadataHelper.extractAndCacheArtwork(
                                this@GlimpsePlaybackService,
                                mediaUri
                            )
                        }
                        if (artFile != null && artBytes != null && lastSyncedArtworkUri == uriStr) {
                            NanoPlaybackStateStore.updateActiveTrack(
                                context = this@GlimpsePlaybackService,
                                uriString = uriStr,
                                title = title,
                                artist = artist,
                                durationMs = player.duration.coerceAtLeast(dur),
                                positionMs = player.currentPosition.coerceAtLeast(pos),
                                isPlaying = player.isPlaying,
                                artworkFilePath = artFile.absolutePath
                            )
                            val artUri = MediaSessionMetadataHelper.resolveContentArtworkUri(
                                this@GlimpsePlaybackService,
                                artFile
                            )
                            val activeItem = player.currentMediaItem
                            if (activeItem != null &&
                                (activeItem.localConfiguration?.uri?.toString() ?: activeItem.mediaId) == uriStr
                            ) {
                                val updatedMeta = activeItem.mediaMetadata.buildUpon()
                                    .setArtworkData(artBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
                                    .apply { if (artUri != null) setArtworkUri(artUri) }
                                    .build()
                                val updatedItem = activeItem.buildUpon().setMediaMetadata(updatedMeta).build()
                                runCatching {
                                    player.replaceMediaItem(player.currentMediaItemIndex, updatedItem)
                                }
                            }
                            NanoMusicWidgetUpdater.requestUpdate(this@GlimpsePlaybackService)
                            mediaSession?.let { sess ->
                                runCatching { onUpdateNotification(sess, false) }
                            }
                        }
                    }
                }
            }
        } else {
            NanoPlaybackStateStore.updatePlaybackState(
                context = this,
                isPlaying = explicitPlaying,
                positionMs = pos,
                durationMs = dur.takeIf { it > 0L }
            )
        }
        NanoMusicWidgetUpdater.requestUpdate(this)
    }

    private fun handleWidgetTogglePlay() {
        val session = mediaSession ?: return
        val player = session.player
        if (player.mediaItemCount > 0) {
            if (player.isPlaying) {
                player.pause()
            } else {
                if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                    if (player.playbackState == Player.STATE_ENDED) {
                        player.seekTo(0L)
                    }
                    player.prepare()
                }
                player.play()
            }
            syncPlayerToNanoStore(player, explicitPlaying = player.playWhenReady || player.isPlaying)
            runCatching { onUpdateNotification(session, true) }
            return
        }

        serviceScope.launch {
            val prepared = withContext(Dispatchers.IO) {
                val candidate = NanoPlaybackStateStore.resolveResumptionCandidate(this@GlimpsePlaybackService)
                    ?: return@withContext null
                val (artFile, artBytes) = MediaSessionMetadataHelper.extractAndCacheArtwork(
                    this@GlimpsePlaybackService,
                    candidate.uri
                )
                val artUri = MediaSessionMetadataHelper.resolveContentArtworkUri(
                    this@GlimpsePlaybackService,
                    artFile
                )
                Triple(candidate, artFile?.absolutePath, MediaSessionMetadataHelper.buildRichMediaItem(
                    uri = candidate.uri,
                    title = candidate.title,
                    artist = candidate.artist,
                    artworkBytes = artBytes,
                    artworkUri = artUri,
                    durationMs = candidate.durationMs
                ))
            } ?: return@launch

            val (candidate, artPath, richItem) = prepared
            unwrapExoPlayer(player)?.let { exo ->
                VideoAudioModeController.applyAudioOnlyTrackMode(exo, true)
            }
            player.setMediaItem(richItem, candidate.positionMs.coerceAtLeast(0L))
            player.prepare()
            player.play()
            NanoPlaybackStateStore.updateActiveTrack(
                context = this@GlimpsePlaybackService,
                uriString = candidate.uri.toString(),
                title = candidate.title,
                artist = candidate.artist,
                durationMs = candidate.durationMs,
                positionMs = candidate.positionMs,
                isPlaying = true,
                artworkFilePath = artPath,
                sourceLabel = candidate.sourceLabel
            )
            NanoMusicWidgetUpdater.requestUpdate(this@GlimpsePlaybackService)
            runCatching { onUpdateNotification(session, true) }
        }
    }

    private fun handleWidgetCycleSource() {
        val session = mediaSession ?: return
        val player = session.player
        val currentUri = player.currentMediaItem?.localConfiguration?.uri?.toString()
            ?: NanoPlaybackStateStore.loadSnapshot(this).uriString

        serviceScope.launch {
            val nextPrepared = withContext(Dispatchers.IO) {
                val candidate = NanoPlaybackStateStore.resolveNextPlayableCandidate(
                    this@GlimpsePlaybackService,
                    currentUri
                ) ?: return@withContext null
                val (artFile, artBytes) = MediaSessionMetadataHelper.extractAndCacheArtwork(
                    this@GlimpsePlaybackService,
                    candidate.uri
                )
                val artUri = MediaSessionMetadataHelper.resolveContentArtworkUri(
                    this@GlimpsePlaybackService,
                    artFile
                )
                Triple(candidate, artFile?.absolutePath, MediaSessionMetadataHelper.buildRichMediaItem(
                    uri = candidate.uri,
                    title = candidate.title,
                    artist = candidate.artist,
                    artworkBytes = artBytes,
                    artworkUri = artUri,
                    durationMs = candidate.durationMs
                ))
            } ?: return@launch

            val (candidate, artPath, richItem) = nextPrepared
            unwrapExoPlayer(player)?.let { exo ->
                VideoAudioModeController.applyAudioOnlyTrackMode(exo, true)
            }
            player.setMediaItem(richItem, candidate.positionMs.coerceAtLeast(0L))
            player.prepare()
            player.play()
            NanoPlaybackStateStore.updateActiveTrack(
                context = this@GlimpsePlaybackService,
                uriString = candidate.uri.toString(),
                title = candidate.title,
                artist = candidate.artist,
                durationMs = candidate.durationMs,
                positionMs = candidate.positionMs,
                isPlaying = true,
                artworkFilePath = artPath,
                sourceLabel = candidate.sourceLabel
            )
            NanoMusicWidgetUpdater.requestUpdate(this@GlimpsePlaybackService)
            runCatching { onUpdateNotification(session, true) }
        }
    }

    private fun handleWidgetSkipPrevious() {
        val handledByBridge = GlimpsePlaybackTransportBridge.onSkipPrevious?.invoke() == true
        if (!handledByBridge) {
            mediaSession?.player?.let { p ->
                if (p.hasPreviousMediaItem()) p.seekToPreviousMediaItem() else p.seekTo(0L)
            }
        }
        NanoMusicWidgetUpdater.requestUpdate(this)
    }

    private fun handleWidgetSkipNext() {
        val handledByBridge = GlimpsePlaybackTransportBridge.onSkipNext?.invoke() == true
        if (!handledByBridge) {
            val p = mediaSession?.player
            if (p != null && p.hasNextMediaItem()) {
                p.seekToNextMediaItem()
            } else {
                handleWidgetCycleSource()
            }
        }
        NanoMusicWidgetUpdater.requestUpdate(this)
    }

    private fun handleWidgetToggleLike() {
        val nextLiked = NanoPlaybackStateStore.toggleLikedState(this)
        mediaSession?.let { session ->
            session.setCustomLayout(
                listOf(
                    GlimpseMediaNotificationProvider.buildToggleLikeCommandButton(nextLiked),
                    GlimpseMediaNotificationProvider.buildStopMusicCommandButton()
                )
            )
            runCatching { onUpdateNotification(session, true) }
        }
        NanoMusicWidgetUpdater.requestUpdate(this)
    }

    private inner class GlimpseSessionCallback : MediaSession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = SessionCommands.Builder()
                .add(SessionCommand(GlimpseAudioSessionPolicy.ACTION_STOP_MUSIC_MODE, Bundle.EMPTY))
                .add(SessionCommand(GlimpseAudioSessionPolicy.ACTION_TOGGLE_LIKE, Bundle.EMPTY))
                .build()
            val playerCommands = Player.Commands.Builder()
                .addAll(
                    Player.COMMAND_PLAY_PAUSE,
                    Player.COMMAND_PREPARE,
                    Player.COMMAND_STOP,
                    Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
                    Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_MEDIA_ITEM,
                    Player.COMMAND_SET_MEDIA_ITEM,
                    Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                    Player.COMMAND_GET_METADATA,
                    Player.COMMAND_GET_TIMELINE,
                    Player.COMMAND_SET_SPEED_AND_PITCH,
                    Player.COMMAND_SET_VOLUME,
                    Player.COMMAND_GET_VOLUME
                )
                .build()

            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .setAvailablePlayerCommands(playerCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            if (customCommand.customAction == GlimpseAudioSessionPolicy.ACTION_STOP_MUSIC_MODE) {
                GlimpsePlaybackTransportBridge.onStopMusicMode?.invoke()
                stopService(this@GlimpsePlaybackService)
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            if (customCommand.customAction == GlimpseAudioSessionPolicy.ACTION_TOGGLE_LIKE) {
                handleWidgetToggleLike()
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            serviceScope.launch {
                val resolved = withContext(Dispatchers.IO) {
                    val candidate = NanoPlaybackStateStore.resolveResumptionCandidate(this@GlimpsePlaybackService)
                        ?: return@withContext null
                    val (artFile, artBytes) = MediaSessionMetadataHelper.extractAndCacheArtwork(
                        this@GlimpsePlaybackService,
                        candidate.uri
                    )
                    val artUri = MediaSessionMetadataHelper.resolveContentArtworkUri(
                        this@GlimpsePlaybackService,
                        artFile
                    )
                    val item = MediaSessionMetadataHelper.buildRichMediaItem(
                        uri = candidate.uri,
                        title = candidate.title,
                        artist = candidate.artist,
                        artworkBytes = artBytes,
                        artworkUri = artUri,
                        durationMs = candidate.durationMs
                    )
                    Triple(candidate, artFile?.absolutePath, item)
                }

                if (resolved == null) {
                    future.setException(IllegalStateException("No playable media available for resumption"))
                } else {
                    val (candidate, artPath, item) = resolved
                    unwrapExoPlayer(mediaSession.player)?.let { exo ->
                        VideoAudioModeController.applyAudioOnlyTrackMode(exo, true)
                    }
                    NanoPlaybackStateStore.updateActiveTrack(
                        context = this@GlimpsePlaybackService,
                        uriString = candidate.uri.toString(),
                        title = candidate.title,
                        artist = candidate.artist,
                        durationMs = candidate.durationMs,
                        positionMs = candidate.positionMs,
                        isPlaying = true,
                        artworkFilePath = artPath,
                        sourceLabel = candidate.sourceLabel
                    )
                    NanoMusicWidgetUpdater.requestUpdate(this@GlimpsePlaybackService)
                    future.set(
                        MediaSession.MediaItemsWithStartPosition(
                            listOf(item),
                            0,
                            candidate.positionMs.coerceAtLeast(0L)
                        )
                    )
                }
            }
            return future
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Media & Audio Playback",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Controls for Glimpse media, lockscreen & Audio-Only playback"
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun promoteForegroundImmediately(title: String?) {
        val contentPi = buildOpenPlayerPendingIntent(this)
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_scan_notification)
            .setContentTitle(title?.takeIf { it.isNotBlank() } ?: "Glimpse Audio")
            .setContentText("Media session ready")
            .setContentIntent(contentPi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .build()

        try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(this, MEDIA_NOTIFICATION_ID, notification, fgsType)
            hasPromotedForeground = true
            android.util.Log.i("GlimpsePlaybackSvc", "promoteForegroundImmediately OK (fgsType=$fgsType)")
        } catch (se: SecurityException) {
            android.util.Log.e("GlimpsePlaybackSvc", "SecurityException promoting mediaPlayback FGS", se)
        } catch (t: Throwable) {
            android.util.Log.e("GlimpsePlaybackSvc", "Failed promoting mediaPlayback FGS", t)
        }
    }

    companion object {
        private const val CHANNEL_ID = "glimpse_background_audio"
        private const val SESSION_ID = "glimpse_nano_media_session"
        private const val MEDIA_NOTIFICATION_ID = 3041
        private const val EXTRA_MEDIA_TITLE = "extra_media_title"

        const val ACTION_WIDGET_TOGGLE_PLAY = "com.example.photo.action.SERVICE_WIDGET_TOGGLE_PLAY"
        const val ACTION_WIDGET_PREV = "com.example.photo.action.SERVICE_WIDGET_PREV"
        const val ACTION_WIDGET_NEXT = "com.example.photo.action.SERVICE_WIDGET_NEXT"
        const val ACTION_WIDGET_TOGGLE_LIKE = "com.example.photo.action.SERVICE_WIDGET_TOGGLE_LIKE"
        const val ACTION_WIDGET_CYCLE_SOURCE = "com.example.photo.action.SERVICE_WIDGET_CYCLE_SOURCE"
        const val EXTRA_OPEN_NANO_PLAYER = "extra_open_nano_player"
        const val EXTRA_NANO_URI = "extra_nano_uri"
        const val EXTRA_NANO_TITLE = "extra_nano_title"
        const val EXTRA_NANO_DURATION_MS = "extra_nano_duration_ms"

        @Volatile
        internal var sharedPlayer: ExoPlayer? = null

        @Volatile
        internal var ownsPlayer: Boolean = false

        @Volatile
        internal var isMusicModeSessionActive: Boolean = false

        @Volatile
        private var activeServiceRef: GlimpsePlaybackService? = null

        @Volatile
        internal var pendingMetadataOverride: Pair<String, MediaMetadata>? = null

        private val mainHandler = Handler(Looper.getMainLooper())

        fun buildOpenPlayerIntent(context: Context): Intent {
            val snapshot = NanoPlaybackStateStore.loadSnapshot(context)
            return Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NEW_TASK
                putExtra(EXTRA_OPEN_NANO_PLAYER, true)
                putExtra(EXTRA_NANO_URI, snapshot.uriString)
                putExtra(EXTRA_NANO_TITLE, snapshot.title)
                putExtra(EXTRA_NANO_DURATION_MS, snapshot.durationMs)
            }
        }

        private fun buildOpenPlayerPendingIntent(context: Context): PendingIntent {
            return PendingIntent.getActivity(
                context,
                3042,
                buildOpenPlayerIntent(context),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun onOpenActiveSessionFromNotification(): Boolean {
            return GlimpsePlaybackTransportBridge.onOpenActiveSession?.invoke() ?: false
        }

        fun updateSessionArtwork(
            context: Context,
            uriString: String,
            title: String,
            artist: String,
            artworkBytes: ByteArray?,
            artworkUri: Uri?,
            artworkFilePath: String?,
            durationMs: Long
        ) {
            val richMeta = MediaSessionMetadataHelper.buildRichMediaMetadata(
                title = title,
                artist = artist,
                artworkBytes = artworkBytes,
                artworkUri = artworkUri,
                durationMs = durationMs.takeIf { it > 0L }
            )
            pendingMetadataOverride = uriString to richMeta
            val active = sharedPlayer
            NanoPlaybackStateStore.updateActiveTrack(
                context = context,
                uriString = uriString,
                title = title,
                artist = artist,
                durationMs = durationMs.coerceAtLeast(active?.duration?.coerceAtLeast(0L) ?: 0L),
                positionMs = active?.currentPosition?.coerceAtLeast(0L) ?: 0L,
                isPlaying = active?.let { it.playWhenReady || it.isPlaying } ?: false,
                artworkFilePath = artworkFilePath
            )
            NanoMusicWidgetUpdater.requestUpdate(context)

            mainHandler.post {
                val svc = activeServiceRef ?: return@post
                val session = svc.mediaSession ?: return@post
                (session.player as? GlimpseSessionPlayerWrapper)?.setEnrichedMetadata(uriString, richMeta)
                runCatching { svc.onUpdateNotification(session, true) }
            }
        }

        fun transferPlayerOwnershipToService() {
            if (sharedPlayer != null) {
                ownsPlayer = true
                isMusicModeSessionActive = true
            }
        }

        fun startWithPlayer(
            context: Context,
            player: ExoPlayer,
            title: String? = null,
            artist: String? = null,
            uriString: String? = null,
            durationMs: Long = 0L
        ) {
            sharedPlayer = player
            ownsPlayer = false
            isMusicModeSessionActive = true
            runCatching { player.setWakeMode(C.WAKE_MODE_LOCAL) }
            val resolvedUri = uriString
                ?: player.currentMediaItem?.localConfiguration?.uri?.toString()
                ?: ""
            val resolvedTitle = title
                ?: player.currentMediaItem?.mediaMetadata?.title?.toString()
                ?: "Glimpse Audio"
            val resolvedArtist = artist?.takeIf { it.isNotBlank() }
                ?: GlimpseAudioSessionPolicy.DEFAULT_MUSIC_MODE_ARTIST
            if (resolvedUri.isNotBlank()) {
                val baseMeta = MediaSessionMetadataHelper.buildRichMediaMetadata(
                    title = resolvedTitle,
                    artist = resolvedArtist,
                    durationMs = durationMs.takeIf { it > 0L }
                )
                pendingMetadataOverride = resolvedUri to baseMeta
                NanoPlaybackStateStore.updateActiveTrack(
                    context = context,
                    uriString = resolvedUri,
                    title = resolvedTitle,
                    artist = resolvedArtist,
                    durationMs = durationMs.coerceAtLeast(player.duration.coerceAtLeast(0L)),
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                    isPlaying = player.playWhenReady || player.isPlaying
                )
                NanoMusicWidgetUpdater.requestUpdate(context)
            }
            try {
                val intent = Intent(context, GlimpsePlaybackService::class.java).apply {
                    if (!resolvedTitle.isNullOrBlank()) putExtra(EXTRA_MEDIA_TITLE, resolvedTitle)
                }
                ContextCompat.startForegroundService(context, intent)
                android.util.Log.i("GlimpsePlaybackSvc", "startForegroundService dispatched for '$resolvedTitle'")
            } catch (t: Throwable) {
                android.util.Log.e("GlimpsePlaybackSvc", "startForegroundService failed", t)
            }
        }

        fun togglePlayFromWidget(context: Context) {
            val active = sharedPlayer
            if (active != null && active.mediaItemCount > 0) {
                val nowPlaying = active.isPlaying
                if (nowPlaying) {
                    active.pause()
                } else {
                    if (active.playbackState == Player.STATE_IDLE || active.playbackState == Player.STATE_ENDED) {
                        if (active.playbackState == Player.STATE_ENDED) active.seekTo(0L)
                        active.prepare()
                    }
                    active.play()
                }
                NanoPlaybackStateStore.updatePlaybackState(
                    context = context,
                    isPlaying = !nowPlaying,
                    positionMs = active.currentPosition.coerceAtLeast(0L),
                    durationMs = active.duration.coerceAtLeast(0L).takeIf { it > 0L }
                )
                NanoMusicWidgetUpdater.requestUpdate(context)
                return
            }

            val intent = Intent(context, GlimpsePlaybackService::class.java).apply {
                action = ACTION_WIDGET_TOGGLE_PLAY
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun cycleSourceFromWidget(context: Context) {
            val intent = Intent(context, GlimpsePlaybackService::class.java).apply {
                action = ACTION_WIDGET_CYCLE_SOURCE
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun skipPreviousFromWidget(context: Context) {
            val intent = Intent(context, GlimpsePlaybackService::class.java).apply {
                action = ACTION_WIDGET_PREV
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun skipNextFromWidget(context: Context) {
            val intent = Intent(context, GlimpsePlaybackService::class.java).apply {
                action = ACTION_WIDGET_NEXT
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun toggleLikeFromWidget(context: Context) {
            val intent = Intent(context, GlimpsePlaybackService::class.java).apply {
                action = ACTION_WIDGET_TOGGLE_LIKE
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopService(context: Context) {
            android.util.Log.i("GlimpsePlaybackSvc", "stopService called", Exception("stopService stack"))
            isMusicModeSessionActive = false
            pendingMetadataOverride = null
            runCatching {
                context.stopService(Intent(context, GlimpsePlaybackService::class.java))
            }
            sharedPlayer = null
            ownsPlayer = false
            NanoPlaybackStateStore.updatePlaybackState(context, isPlaying = false)
            NanoMusicWidgetUpdater.requestUpdate(context)
        }
    }
}

/**
 * [ForwardingPlayer] wrapper that bridges Media3 Notification / Lockscreen / Bluetooth
 * `Previous` & `Next` actions to [YtVideoPlaybackController]'s live queue AND injects
 * async extracted album/frame artwork cleanly without reloading [ExoPlayer].
 */
@OptIn(UnstableApi::class)
internal class GlimpseSessionPlayerWrapper(
    delegate: Player
) : ForwardingPlayer(delegate) {

    private val proxyListeners = CopyOnWriteArraySet<Player.Listener>()

    @Volatile
    private var enrichedUriString: String? = null

    @Volatile
    private var enrichedMetadata: MediaMetadata? = null

    fun unwrapDelegate(): Player = wrappedPlayer

    fun setEnrichedMetadata(uriString: String?, richMetadata: MediaMetadata) {
        enrichedUriString = uriString
        enrichedMetadata = richMetadata
        proxyListeners.forEach { listener ->
            runCatching { listener.onMediaMetadataChanged(richMetadata) }
        }
    }

    override fun addListener(listener: Player.Listener) {
        proxyListeners.add(listener)
        super.addListener(listener)
    }

    override fun removeListener(listener: Player.Listener) {
        proxyListeners.remove(listener)
        super.removeListener(listener)
    }

    override fun getMediaMetadata(): MediaMetadata {
        val currentUri = currentMediaItem?.localConfiguration?.uri?.toString()
        val rich = enrichedMetadata
        return if (rich != null && (enrichedUriString == null || enrichedUriString == currentUri)) {
            rich
        } else {
            super.getMediaMetadata()
        }
    }

    override fun getCurrentMediaItem(): MediaItem? {
        val item = super.getCurrentMediaItem() ?: return null
        val currentUri = item.localConfiguration?.uri?.toString()
        val rich = enrichedMetadata
        return if (rich != null && (enrichedUriString == null || enrichedUriString == currentUri)) {
            item.buildUpon().setMediaMetadata(rich).build()
        } else {
            item
        }
    }

    override fun getAvailableCommands(): Player.Commands {
        val base = super.getAvailableCommands()
        return if (GlimpsePlaybackTransportBridge.hasQueueNavigation?.invoke() == true) {
            base.buildUpon()
                .addAll(
                    COMMAND_SEEK_TO_PREVIOUS,
                    COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    COMMAND_SEEK_TO_NEXT,
                    COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
                )
                .build()
        } else {
            base
        }
    }

    override fun isCommandAvailable(command: Int): Boolean {
        if (GlimpsePlaybackTransportBridge.hasQueueNavigation?.invoke() == true &&
            (command == COMMAND_SEEK_TO_PREVIOUS ||
                command == COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ||
                command == COMMAND_SEEK_TO_NEXT ||
                command == COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
        ) {
            return true
        }
        return super.isCommandAvailable(command)
    }

    override fun hasPreviousMediaItem(): Boolean {
        return GlimpsePlaybackTransportBridge.hasQueueNavigation?.invoke() == true || super.hasPreviousMediaItem()
    }

    override fun hasNextMediaItem(): Boolean {
        return GlimpsePlaybackTransportBridge.hasQueueNavigation?.invoke() == true || super.hasNextMediaItem()
    }

    override fun seekToPrevious() {
        if (GlimpsePlaybackTransportBridge.onSkipPrevious?.invoke() == true) return
        super.seekToPrevious()
    }

    override fun seekToPreviousMediaItem() {
        if (GlimpsePlaybackTransportBridge.onSkipPrevious?.invoke() == true) return
        super.seekToPreviousMediaItem()
    }

    override fun seekToNext() {
        if (GlimpsePlaybackTransportBridge.onSkipNext?.invoke() == true) return
        super.seekToNext()
    }

    override fun seekToNextMediaItem() {
        if (GlimpsePlaybackTransportBridge.onSkipNext?.invoke() == true) return
        super.seekToNextMediaItem()
    }
}
