package com.example.photo.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.photo.engine.extensions.DynamicPluginHost
import com.example.photo.engine.extensions.EnrichedItemMetadata
import com.example.photo.engine.extensions.ExtensionPackManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.player.MediaTitleArtResolver
import com.example.photo.engine.player.ResolvedMediaTitleArt
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.ShareExportEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure policy & metadata formatting helpers for the 2-second Cinematic Idle Pause Overlay.
 */
object CinematicIdlePausePolicy {

    const val IDLE_PAUSE_DELAY_MS: Long = 2_000L
    const val INTRO_METADATA_DURATION_MS: Long = 10_000L
    const val ENTER_FADE_MS: Int = 400
    const val EXIT_FADE_MS: Int = 200
    const val INTRO_EXIT_FADE_MS: Int = 500

    private val KNOWN_VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "webm", "mov", "m4v", "avi", "3gp", "ts", "flv", "wmv"
    )

    fun stripVideoExtension(filename: String): String {
        val trimmed = filename.trim()
        if (trimmed.isEmpty()) return "Untitled Video"
        val dotIdx = trimmed.lastIndexOf('.')
        if (dotIdx <= 0 || dotIdx >= trimmed.length - 1) return trimmed
        val ext = trimmed.substring(dotIdx + 1).lowercase(Locale.ROOT)
        return if (ext in KNOWN_VIDEO_EXTENSIONS) {
            trimmed.substring(0, dotIdx).ifBlank { trimmed }
        } else {
            trimmed
        }
    }

    fun formatDateLabel(dateAdded: Long): String {
        if (dateAdded <= 0L) return ""
        val millis = if (dateAdded < 10_000_000_000L) dateAdded * 1000L else dateAdded
        return runCatching {
            SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(millis))
        }.getOrDefault("")
    }

    fun formatDurationReadable(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val totalSec = durationMs / 1000L
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return when {
            hours > 0L -> "${hours}h ${mins}m"
            mins > 0L -> "$mins min"
            else -> "${secs.coerceAtLeast(1L)}s"
        }
    }

    fun sanitizeChapterTitle(raw: String?): String? {
        val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (cleaned.contains("[SponsorBlock]", ignoreCase = true) ||
            cleaned.contains("SponsorBlock", ignoreCase = true)
        ) {
            return null
        }
        return cleaned
    }

    fun buildSubtitleLine(
        folderName: String?,
        dateAdded: Long,
        activeChapterTitle: String?
    ): String {
        val parts = mutableListOf<String>()
        folderName?.trim()?.takeIf { it.isNotEmpty() }?.let { parts += it }
        sanitizeChapterTitle(activeChapterTitle)?.let { parts += it }
            ?: formatDateLabel(dateAdded).takeIf { it.isNotEmpty() }?.let { parts += "Captured $it" }
        return parts.joinToString(" · ")
    }

    fun buildRemoteMetadataLine(
        remoteRating: Float?,
        durationMs: Long,
        releaseYear: Int?,
        genresLabel: String?
    ): Pair<String?, String> {
        val ratingStr = remoteRating?.takeIf { it > 0f }?.let {
            String.format(Locale.US, "%.1f", it)
        }
        val tail = buildList {
            formatDurationReadable(durationMs).takeIf { it.isNotEmpty() }?.let { add(it) }
            if (releaseYear != null && releaseYear > 1900) {
                add(releaseYear.toString())
            }
            genresLabel?.trim()?.takeIf { it.isNotEmpty() }?.let {
                add(it.replace(" · ", " • "))
            }
        }.joinToString(" • ")
        return ratingStr to tail
    }

    fun buildLocalTechLine(
        resolutionLabel: String,
        frameRate: Float,
        codecLabel: String,
        sizeBytes: Long
    ): String {
        return buildList {
            resolutionLabel.trim().takeIf { it.isNotEmpty() }?.let { add(it) }
            if (frameRate >= 1f) {
                add("${frameRate.roundToInt()} FPS")
            }
            codecLabel.trim().takeIf { it.isNotEmpty() }?.let { add(it) }
            if (sizeBytes > 0L) {
                add(ShareExportEngine.formatTotalBytes(sizeBytes))
            }
        }.joinToString(" • ")
    }

    fun buildTechBadgesLine(
        resolutionLabel: String,
        frameRate: Float,
        durationMs: Long,
        codecLabel: String,
        sizeBytes: Long,
        remoteRating: Float? = null,
        releaseYear: Int? = null,
        genresLabel: String? = null
    ): String {
        val parts = mutableListOf<String>()
        if (remoteRating != null && remoteRating > 0f) {
            parts += String.format(Locale.US, "★ %.1f", remoteRating)
        }
        formatDurationReadable(durationMs).takeIf { it.isNotEmpty() }?.let { parts += it }
        if (releaseYear != null && releaseYear > 1900) {
            parts += releaseYear.toString()
        }
        genresLabel?.trim()?.takeIf { it.isNotEmpty() }?.let { parts += it }
        resolutionLabel.trim().takeIf { it.isNotEmpty() }?.let { parts += it }
        if (frameRate >= 1f) {
            parts += "${frameRate.roundToInt()} FPS"
        }
        codecLabel.trim().takeIf { it.isNotEmpty() }?.let { parts += it }
        if (sizeBytes > 0L) {
            parts += ShareExportEngine.formatTotalBytes(sizeBytes)
        }
        return parts.joinToString(" • ")
    }

    fun resolveContextSummary(
        privateNote: String?,
        digestSummary: String?,
        activeChapterTitle: String?,
        folderName: String?,
        dateAdded: Long,
        remoteSynopsis: String? = null
    ): String? {
        privateNote?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        remoteSynopsis?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        digestSummary?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        val chapter = sanitizeChapterTitle(activeChapterTitle)
        val date = formatDateLabel(dateAdded).takeIf { it.isNotEmpty() }
        val folder = folderName?.trim()?.takeIf { it.isNotEmpty() }
        return when {
            chapter != null && date != null -> "Paused during $chapter • Captured $date"
            chapter != null -> "Paused during $chapter"
            date != null -> "Captured $date"
            folder != null -> "Stored in $folder"
            else -> null
        }
    }

    fun shouldDisplayOverlay(
        isPlaying: Boolean,
        isIdleTimerElapsed: Boolean,
        isScrubbing: Boolean,
        hasActiveSheet: Boolean,
        isLocked: Boolean,
        isInPip: Boolean,
        isAudioOnlyMode: Boolean,
        showMoreVideosOverlay: Boolean
    ): Boolean =
        !isPlaying &&
            isIdleTimerElapsed &&
            !isScrubbing &&
            !hasActiveSheet &&
            !isLocked &&
            !isInPip &&
            !isAudioOnlyMode &&
            !showMoreVideosOverlay
}

/**
 * Cinema-grade 4-line left-vignette Ambient Idle Pause Overlay (`101295.jpg`):
 * 1. Top uppercase eyebrow (`STUDIO` / `CAMERA`) + Official ClearLogo PNG (`maxHeight = 84.dp`)
 *    or Theatrical Stylized Gradient Wordmark (`30–34.sp`).
 * 2. Episode / Chapter / Personal Capture Timestamp context line (`15.sp`).
 * 3. Compact rating + stream technical specs (`12.sp`).
 * 4. Embedded description / TMDB synopsis / on-device AI transcript summary (`13.sp`, max 3 lines).
 */
@Composable
fun CinematicIdlePauseOverlay(
    visible: Boolean,
    isLandscape: Boolean,
    filename: String,
    folderName: String?,
    dateAdded: Long,
    activeChapterTitle: String?,
    resolutionLabel: String,
    frameRate: Float,
    durationMs: Long,
    codecLabel: String,
    sizeBytes: Long,
    privateNote: String?,
    digestSummary: String?,
    isSafeViewLocked: Boolean,
    resolvedTitleArt: ResolvedMediaTitleArt? = null,
    exitFadeMs: Int = CinematicIdlePausePolicy.EXIT_FADE_MS,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val extPackManager = remember(context) { ExtensionPackManager.getInstance(context) }
    val extPacks by extPackManager.packs.collectAsState()
    var pluginMetadata by remember(filename, extPacks) { mutableStateOf<EnrichedItemMetadata?>(null) }
    LaunchedEffect(filename, extPacks) {
        pluginMetadata = DynamicPluginHost.enrichItem(
            context = context,
            itemKey = filename,
            fileName = filename,
            folderName = folderName.orEmpty()
        )
    }
    val fallbackDisplayTitle = remember(filename, resolvedTitleArt, pluginMetadata) {
        pluginMetadata?.displayTitle?.takeIf { it.isNotBlank() }
            ?: resolvedTitleArt?.parsed?.cleanTitle?.takeIf { it.isNotBlank() }
            ?: CinematicIdlePausePolicy.stripVideoExtension(filename)
    }
    val eyebrowText = remember(folderName, resolvedTitleArt) {
        resolvedTitleArt?.eyebrowOverride?.takeIf { it.isNotBlank() }
            ?: folderName?.trim()?.takeIf { it.isNotBlank() }?.uppercase(Locale.ROOT)
    }
    val subtitleLine = remember(filename, folderName, dateAdded, activeChapterTitle, resolvedTitleArt, pluginMetadata) {
        val parsed = resolvedTitleArt?.parsed
        val pluginSubLabel = pluginMetadata?.subtitleLabel
        when {
            !resolvedTitleArt?.effectiveSeasonEpisodeLabel.isNullOrBlank() ->
                resolvedTitleArt!!.effectiveSeasonEpisodeLabel!!
            !pluginSubLabel.isNullOrBlank() -> pluginSubLabel
            parsed?.isCameraOrPersonalShoot == true -> {
                val cap = MediaTitleArtResolver.formatPersonalCaptureLine(folderName, dateAdded)
                activeChapterTitle?.takeIf { it.isNotBlank() } ?: cap
            }
            else -> CinematicIdlePausePolicy.buildSubtitleLine(folderName, dateAdded, activeChapterTitle)
        }
    }
    val (ratingStr, remoteTail) = remember(durationMs, resolvedTitleArt) {
        CinematicIdlePausePolicy.buildRemoteMetadataLine(
            remoteRating = resolvedTitleArt?.remoteRating,
            durationMs = durationMs,
            releaseYear = resolvedTitleArt?.releaseYear,
            genresLabel = resolvedTitleArt?.genresLabel
        )
    }
    val localTechLine = remember(resolutionLabel, frameRate, codecLabel, sizeBytes) {
        CinematicIdlePausePolicy.buildLocalTechLine(
            resolutionLabel = resolutionLabel,
            frameRate = frameRate,
            codecLabel = codecLabel,
            sizeBytes = sizeBytes
        )
    }
    val summaryText = remember(privateNote, digestSummary, activeChapterTitle, folderName, dateAdded, resolvedTitleArt) {
        CinematicIdlePausePolicy.resolveContextSummary(
            privateNote = privateNote,
            digestSummary = digestSummary,
            activeChapterTitle = activeChapterTitle,
            folderName = folderName,
            dateAdded = dateAdded,
            remoteSynopsis = resolvedTitleArt?.synopsis
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(CinematicIdlePausePolicy.ENTER_FADE_MS)),
        exit = fadeOut(tween(exitFadeMs)),
        modifier = modifier.fillMaxSize()
    ) {
        val vignetteBase = if (colors.isDark) Color.Black else Color(0xFF0A0B10)
        val vignetteBrush = remember(colors.isDark) {
            Brush.horizontalGradient(
                0.0f to vignetteBase.copy(alpha = 0.92f),
                0.38f to vignetteBase.copy(alpha = 0.78f),
                0.55f to vignetteBase.copy(alpha = 0.42f),
                0.76f to Color.Transparent
            )
        }
        val wordmarkBrush = remember {
            Brush.linearGradient(
                colors = listOf(
                    Color(0xFFFFFFFF),
                    Color(0xFFE5E7EB),
                    Color(0xFFA8B3C4)
                )
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(vignetteBrush)
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(
                    horizontal = if (isLandscape) 34.dp else 22.dp,
                    vertical = if (isLandscape) 24.dp else 32.dp
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Column(
                modifier = if (isLandscape) {
                    Modifier.fillMaxWidth(0.36f)
                } else {
                    Modifier.fillMaxWidth(0.68f)
                },
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!eyebrowText.isNullOrBlank()) {
                    Text(
                        text = eyebrowText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White.copy(alpha = 0.70f),
                            fontSize = 11.sp,
                            letterSpacing = 1.6.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val logoFile = resolvedTitleArt?.cachedLogoFile?.takeIf { it.exists() && it.length() > 128L }
                if (logoFile != null) {
                    AsyncImage(
                        model = remember(logoFile.absolutePath) {
                            ImageRequest.Builder(context)
                                .data(logoFile)
                                .crossfade(250)
                                .build()
                        },
                        imageLoader = AppImageLoader.get(context),
                        contentDescription = fallbackDisplayTitle,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.CenterStart,
                        modifier = Modifier
                            .heightIn(min = 42.dp, max = if (isLandscape) 84.dp else 64.dp)
                            .widthIn(max = if (isLandscape) 320.dp else 260.dp)
                    )
                } else {
                    Text(
                        text = fallbackDisplayTitle,
                        style = TextStyle(
                            brush = wordmarkBrush,
                            fontSize = if (isLandscape) 34.sp else 30.sp,
                            lineHeight = if (isLandscape) 40.sp else 36.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-0.8).sp,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.78f),
                                offset = Offset(0f, 3f),
                                blurRadius = 12f
                            )
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (subtitleLine.isNotBlank()) {
                    Text(
                        text = subtitleLine,
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!ratingStr.isNullOrBlank() || remoteTail.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (!ratingStr.isNullOrBlank()) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = Color(0xFFFBBF24),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (remoteTail.isNotBlank()) "$ratingStr • $remoteTail" else ratingStr,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = Color.White.copy(alpha = 0.86f),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = remoteTail,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = Color.White.copy(alpha = 0.84f),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (localTechLine.isNotBlank()) {
                    Text(
                        text = localTechLine,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = Color.White.copy(alpha = 0.68f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!isSafeViewLocked && !summaryText.isNullOrBlank()) {
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color.White.copy(alpha = 0.84f),
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        ),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
    }
}
