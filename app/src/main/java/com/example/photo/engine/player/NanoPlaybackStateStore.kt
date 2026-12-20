package com.example.photo.engine.player

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

enum class NanoWidgetThemeStyle(val label: String) {
    LIGHT("Light"),
    DARK("Dark");

    companion object {
        fun fromStored(raw: String?): NanoWidgetThemeStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DARK
    }
}

data class NanoPlaybackSnapshot(
    val uriString: String = "",
    val title: String = "Glimpse Audio",
    val artist: String = "Glimpse Media",
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isLiked: Boolean = false,
    val artworkFilePath: String = "",
    val sourceLabel: String = "Local Media",
    val widgetThemeStyle: NanoWidgetThemeStyle = NanoWidgetThemeStyle.DARK,
    val updatedAtMs: Long = 0L
) {
    val hasMedia: Boolean
        get() = uriString.isNotBlank()
}

data class NanoPlayableCandidate(
    val uri: Uri,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val positionMs: Long,
    val sourceLabel: String
)

/**
 * Process-safe + SharedPreferences-backed persistence store backing:
 * 1. `GlimpsePlaybackService.onPlaybackResumption` (cold-start system media & lockscreen play).
 * 2. Jetpack Glance `NanoMusicGlanceWidget` (`2x1` / `1x2` pill state & instant artwork).
 * 3. In-app `Add Nano Music Widget` Light/Dark style selection.
 */
object NanoPlaybackStateStore {

    private const val PREFS_NAME = "nano_playback_state_prefs"
    private const val KEY_URI = "uri_string"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_DURATION_MS = "duration_ms"
    private const val KEY_POSITION_MS = "position_ms"
    private const val KEY_IS_PLAYING = "is_playing"
    private const val KEY_IS_LIKED = "is_liked"
    private const val KEY_ARTWORK_PATH = "artwork_path"
    private const val KEY_SOURCE_LABEL = "source_label"
    private const val KEY_WIDGET_THEME = "widget_theme_style"
    private const val KEY_UPDATED_AT = "updated_at_ms"

    private val _snapshotFlow = MutableStateFlow(NanoPlaybackSnapshot())
    val snapshotFlow: StateFlow<NanoPlaybackSnapshot> = _snapshotFlow.asStateFlow()

    @VisibleForTesting
    fun formatTrackTitle(rawTitle: String?): String {
        val cleaned = rawTitle.orEmpty().trim()
        if (cleaned.isBlank()) return "Glimpse Audio"
        val withoutExt = cleaned.replace(
            Regex("""\.(mp4|mkv|avi|mov|wmv|flv|webm|mpeg|mpg|3gp|ts|m4v|vob|mp3|m4a|aac|flac|wav|ogg)$""", RegexOption.IGNORE_CASE),
            ""
        ).trim()
        return withoutExt.ifBlank { cleaned }
    }

    fun loadSnapshot(context: Context): NanoPlaybackSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val loaded = NanoPlaybackSnapshot(
            uriString = prefs.getString(KEY_URI, "") ?: "",
            title = prefs.getString(KEY_TITLE, "Glimpse Audio") ?: "Glimpse Audio",
            artist = prefs.getString(KEY_ARTIST, "Glimpse Media") ?: "Glimpse Media",
            durationMs = prefs.getLong(KEY_DURATION_MS, 0L).coerceAtLeast(0L),
            positionMs = prefs.getLong(KEY_POSITION_MS, 0L).coerceAtLeast(0L),
            isPlaying = prefs.getBoolean(KEY_IS_PLAYING, false),
            isLiked = prefs.getBoolean(KEY_IS_LIKED, false),
            artworkFilePath = prefs.getString(KEY_ARTWORK_PATH, "") ?: "",
            sourceLabel = prefs.getString(KEY_SOURCE_LABEL, "Local Media") ?: "Local Media",
            widgetThemeStyle = NanoWidgetThemeStyle.fromStored(prefs.getString(KEY_WIDGET_THEME, null)),
            updatedAtMs = prefs.getLong(KEY_UPDATED_AT, 0L)
        )
        _snapshotFlow.value = loaded
        return loaded
    }

    fun updateActiveTrack(
        context: Context,
        uriString: String,
        title: String,
        artist: String = "Glimpse Media",
        durationMs: Long = 0L,
        positionMs: Long = 0L,
        isPlaying: Boolean? = null,
        artworkFilePath: String? = null,
        sourceLabel: String? = null
    ): NanoPlaybackSnapshot {
        val current = loadSnapshot(context)
        val cleanTitle = formatTrackTitle(title)
        val validArtwork = artworkFilePath
            ?.takeIf { it.isNotBlank() && File(it).exists() }
            ?: if (uriString == current.uriString) current.artworkFilePath else ""
        val next = current.copy(
            uriString = uriString.ifBlank { current.uriString },
            title = cleanTitle,
            artist = artist.trim().ifBlank { "Glimpse Media" },
            durationMs = durationMs.coerceAtLeast(0L),
            positionMs = positionMs.coerceAtLeast(0L),
            isPlaying = isPlaying ?: current.isPlaying,
            artworkFilePath = validArtwork,
            sourceLabel = sourceLabel?.takeIf { it.isNotBlank() } ?: current.sourceLabel,
            updatedAtMs = System.currentTimeMillis()
        )
        saveSnapshot(context, next)
        return next
    }

    fun updatePlaybackState(
        context: Context,
        isPlaying: Boolean,
        positionMs: Long? = null,
        durationMs: Long? = null
    ): NanoPlaybackSnapshot {
        val current = loadSnapshot(context)
        val next = current.copy(
            isPlaying = isPlaying,
            positionMs = positionMs?.coerceAtLeast(0L) ?: current.positionMs,
            durationMs = durationMs?.coerceAtLeast(0L) ?: current.durationMs,
            updatedAtMs = System.currentTimeMillis()
        )
        saveSnapshot(context, next)
        return next
    }

    fun setWidgetThemeStyle(context: Context, style: NanoWidgetThemeStyle): NanoPlaybackSnapshot {
        val current = loadSnapshot(context)
        val next = current.copy(
            widgetThemeStyle = style,
            updatedAtMs = System.currentTimeMillis()
        )
        saveSnapshot(context, next)
        return next
    }

    fun getWidgetThemeStyle(context: Context): NanoWidgetThemeStyle =
        loadSnapshot(context).widgetThemeStyle

    private fun saveSnapshot(context: Context, snapshot: NanoPlaybackSnapshot) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_URI, snapshot.uriString)
            .putString(KEY_TITLE, snapshot.title)
            .putString(KEY_ARTIST, snapshot.artist)
            .putLong(KEY_DURATION_MS, snapshot.durationMs)
            .putLong(KEY_POSITION_MS, snapshot.positionMs)
            .putBoolean(KEY_IS_PLAYING, snapshot.isPlaying)
            .putBoolean(KEY_IS_LIKED, snapshot.isLiked)
            .putString(KEY_ARTWORK_PATH, snapshot.artworkFilePath)
            .putString(KEY_SOURCE_LABEL, snapshot.sourceLabel)
            .putString(KEY_WIDGET_THEME, snapshot.widgetThemeStyle.name)
            .putLong(KEY_UPDATED_AT, snapshot.updatedAtMs)
            .apply()
        _snapshotFlow.value = snapshot
    }

    fun updateLikedState(context: Context, isLiked: Boolean): NanoPlaybackSnapshot {
        val current = loadSnapshot(context)
        val next = current.copy(isLiked = isLiked, updatedAtMs = System.currentTimeMillis())
        saveSnapshot(context, next)
        return next
    }

    fun toggleLikedState(context: Context): Boolean {
        val current = loadSnapshot(context)
        val nextLiked = !current.isLiked
        updateLikedState(context, nextLiked)
        return nextLiked
    }

    /**
     * Resolves a playable candidate for cold-start playback resumption (`MediaButtonReceiver`,
     * system Quick Settings/lockscreen resume, or `NanoMusicGlanceWidget` Play tap).
     */
    fun resolveResumptionCandidate(context: Context): NanoPlayableCandidate? {
        val snapshot = loadSnapshot(context)
        if (snapshot.uriString.isNotBlank()) {
            val parsedUri = runCatching { Uri.parse(snapshot.uriString) }.getOrNull()
            if (parsedUri != null) {
                return NanoPlayableCandidate(
                    uri = parsedUri,
                    title = snapshot.title,
                    artist = snapshot.artist,
                    durationMs = snapshot.durationMs,
                    positionMs = snapshot.positionMs,
                    sourceLabel = snapshot.sourceLabel
                )
            }
        }
        return queryDeviceMediaCandidates(context, limit = 1).firstOrNull()
    }

    /**
     * Cycles across available on-device media sources (`MediaStore.Video` + `MediaStore.Audio`)
     * when the user switches audio source from the Nano Music Player widget.
     */
    fun resolveNextPlayableCandidate(
        context: Context,
        currentUriString: String
    ): NanoPlayableCandidate? {
        val candidates = queryDeviceMediaCandidates(context, limit = 24)
        if (candidates.isEmpty()) return resolveResumptionCandidate(context)
        val currentIdx = candidates.indexOfFirst { it.uri.toString() == currentUriString }
        val nextIdx = if (currentIdx >= 0) (currentIdx + 1) % candidates.size else 0
        return candidates[nextIdx]
    }

    private fun queryDeviceMediaCandidates(
        context: Context,
        limit: Int
    ): List<NanoPlayableCandidate> {
        val result = mutableListOf<NanoPlayableCandidate>()
        // 1. Check audio tracks first (true music/audio files if present)
        runCatching {
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.DURATION
            )
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Audio.Media.DURATION} > 3000",
                null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                while (cursor.moveToNext() && result.size < limit) {
                    val id = cursor.getLong(idCol)
                    val title = formatTrackTitle(cursor.getString(titleCol))
                    val artist = cursor.getString(artistCol)?.takeIf {
                        it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true)
                    } ?: "Music Library"
                    val dur = cursor.getLong(durCol).coerceAtLeast(0L)
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    result += NanoPlayableCandidate(
                        uri = uri,
                        title = title,
                        artist = artist,
                        durationMs = dur,
                        positionMs = 0L,
                        sourceLabel = "Music"
                    )
                }
            }
        }
        // 2. Include recent device videos (played via Glimpse Audio-Only engine)
        if (result.size < limit) {
            runCatching {
                val projection = arrayOf(
                    MediaStore.Video.Media._ID,
                    MediaStore.Video.Media.DISPLAY_NAME,
                    MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
                    MediaStore.Video.Media.DURATION
                )
                context.contentResolver.query(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                    projection,
                    "${MediaStore.Video.Media.DURATION} > 2000",
                    null,
                    "${MediaStore.Video.Media.DATE_ADDED} DESC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                    val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                    val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                    val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                    while (cursor.moveToNext() && result.size < limit) {
                        val id = cursor.getLong(idCol)
                        val title = formatTrackTitle(cursor.getString(nameCol))
                        val folder = cursor.getString(bucketCol)?.takeIf { it.isNotBlank() } ?: "Glimpse Video"
                        val dur = cursor.getLong(durCol).coerceAtLeast(0L)
                        val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                        result += NanoPlayableCandidate(
                            uri = uri,
                            title = title,
                            artist = folder,
                            durationMs = dur,
                            positionMs = 0L,
                            sourceLabel = "Video Audio"
                        )
                    }
                }
            }
        }
        return result
    }
}
