package com.example.photo.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.player.SeriesEpisodeItem
import com.example.photo.engine.player.SeriesGroup
import com.example.photo.ui.components.GlimpseGlassTokens
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel

/**
 * `103146.jpg`-style Cross-Folder `Episodes list` Drawer & Portrait Bottom Sheet (`v8.49.0`):
 * - Landscape fullscreen: ~340.dp right-aligned slide-over Frosted Liquid Glass drawer beside video.
 * - Portrait: adaptive AMOLED Dark / Light Frosted Liquid Glass ModalBottomSheet.
 * - Features interactive Season tabs (`Season 1`, `Season 2`, ...) with white bottom underline,
 *   16:9 Coil VideoFrameDecoder thumbnails, duration badges, source folder pills, and active indicator.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesEpisodesOverlayHost(
    visible: Boolean,
    isLandscape: Boolean,
    seriesGroup: SeriesGroup?,
    activeVideoUriString: String,
    useCinemaDarkSurface: Boolean = isLandscape,
    onSelectEpisode: (SeriesEpisodeItem) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (seriesGroup == null || seriesGroup.flatOrderedEpisodes.size < 2) return

    if (isLandscape) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = modifier
                .fillMaxSize()
                .zIndex(46f)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.36f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            ) {
                AnimatedVisibility(
                    visible = visible,
                    enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                    exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    val drawerShape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
                    Box(
                        modifier = Modifier
                            .width(344.dp)
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .displayCutoutPadding()
                            .padding(vertical = 8.dp)
                            .clip(drawerShape)
                            .background(
                                if (useCinemaDarkSurface) {
                                    Color(0xFF141418).copy(alpha = 0.90f)
                                } else {
                                    GlimpseGlassTokens.sheetContainerColor(LocalAppColors.current.isDark)
                                        .copy(alpha = 0.94f)
                                }
                            )
                            .border(
                                width = 1.dp,
                                brush = Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.24f),
                                        Color.White.copy(alpha = 0.08f)
                                    )
                                ),
                                shape = drawerShape
                            )
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {}
                            )
                    ) {
                        SeriesEpisodesPanelContent(
                            seriesGroup = seriesGroup,
                            activeVideoUriString = activeVideoUriString,
                            forceDarkCinemaPalette = useCinemaDarkSurface,
                            onSelectEpisode = onSelectEpisode,
                            onDismiss = onDismiss
                        )
                    }
                }
            }
        }
    } else if (visible) {
        val colors = LocalAppColors.current
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = sheetState,
            containerColor = if (useCinemaDarkSurface) {
                Color(0xFF141418).copy(alpha = 0.96f)
            } else {
                GlimpseGlassTokens.sheetContainerColor(colors.isDark)
            },
            contentColor = if (useCinemaDarkSurface) Color.White else colors.textPrimary
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 320.dp, max = 560.dp)
                    .navigationBarsPadding()
            ) {
                SeriesEpisodesPanelContent(
                    seriesGroup = seriesGroup,
                    activeVideoUriString = activeVideoUriString,
                    forceDarkCinemaPalette = useCinemaDarkSurface,
                    onSelectEpisode = onSelectEpisode,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

@Composable
private fun SeriesEpisodesPanelContent(
    seriesGroup: SeriesGroup,
    activeVideoUriString: String,
    forceDarkCinemaPalette: Boolean,
    onSelectEpisode: (SeriesEpisodeItem) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val isDarkPalette = forceDarkCinemaPalette || colors.isDark
    val primaryText = if (isDarkPalette) Color.White else colors.textPrimary
    val secondaryText = if (isDarkPalette) Color.White.copy(alpha = 0.68f) else colors.textSecondary
    val cardBorder = if (isDarkPalette) Color.White.copy(alpha = 0.14f) else colors.border
    val cardFill = if (isDarkPalette) Color.White.copy(alpha = 0.06f) else colors.cardFill
    val activeAccent = if (isDarkPalette) Color.White else Color(0xFF0284C7)

    val activeEpisode = remember(seriesGroup, activeVideoUriString) {
        seriesGroup.findEpisode(activeVideoUriString)
    }
    var selectedSeason by remember(seriesGroup.seriesKey) {
        mutableIntStateOf(activeEpisode?.seasonNumber ?: seriesGroup.seasons.firstOrNull() ?: 1)
    }
    LaunchedEffect(activeEpisode?.seasonNumber, seriesGroup.seriesKey) {
        val targetSeason = activeEpisode?.seasonNumber
        if (targetSeason != null && targetSeason in seriesGroup.seasons) {
            selectedSeason = targetSeason
        } else if (selectedSeason !in seriesGroup.seasons) {
            selectedSeason = seriesGroup.seasons.firstOrNull() ?: 1
        }
    }

    val seasonEpisodes = seriesGroup.episodesBySeason[selectedSeason].orEmpty()

    Column(modifier = Modifier.fillMaxSize()) {
        // Header: Folder/series icon + "Episodes list" + Close button (`103146.jpg`)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.VideoLibrary,
                    contentDescription = null,
                    tint = primaryText,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Episodes list",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = primaryText,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(seriesGroup.seriesTitle)
                            append(" • ")
                            append("${seriesGroup.flatOrderedEpisodes.size} eps")
                            if (seriesGroup.isCrossFolder) append(" • All folders")
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = secondaryText,
                            fontSize = 11.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close Episodes list",
                    tint = primaryText,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Interactive Season Tabs Row (`Season 1`, `Season 2`, `Season 3`...) with crisp underline
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            items(seriesGroup.seasons, key = { it }) { seasonNum ->
                val isSelected = seasonNum == selectedSeason
                Column(
                    modifier = Modifier
                        .clickable { selectedSeason = seasonNum }
                        .padding(top = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Season $seasonNum",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = if (isSelected) primaryText else secondaryText,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.sp
                        ),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isSelected) activeAccent else Color.Transparent)
                    )
                }
            }
        }

        HorizontalDivider(color = cardBorder, thickness = 0.75.dp)

        // Episode Cards List (`LazyColumn`)
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                items = seasonEpisodes,
                key = { "${it.seasonNumber}_${it.episodeNumber}_${it.video.uri}" }
            ) { episode ->
                val isPlayingThis = episode.video.uri.toString() == activeVideoUriString
                SeriesEpisodeDrawerCard(
                    episode = episode,
                    isActive = isPlayingThis,
                    showFolderPill = seriesGroup.isCrossFolder,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    cardFill = cardFill,
                    cardBorder = cardBorder,
                    activeAccent = activeAccent,
                    onClick = { onSelectEpisode(episode) }
                )
            }
        }
    }
}

@Composable
private fun SeriesEpisodeDrawerCard(
    episode: SeriesEpisodeItem,
    isActive: Boolean,
    showFolderPill: Boolean,
    primaryText: Color,
    secondaryText: Color,
    cardFill: Color,
    cardBorder: Color,
    activeAccent: Color,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val video = episode.video
    val thumbModel = remember(video.id, video.uri, video.filePath) {
        MediaVideoThumbModel(video.id, video.uri, video.filePath)
    }

    val rowShape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(if (isActive) activeAccent.copy(alpha = 0.14f) else cardFill)
            .border(
                width = if (isActive) 1.2.dp else 0.75.dp,
                color = if (isActive) activeAccent.copy(alpha = 0.72f) else cardBorder,
                shape = rowShape
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 16:9 Video Thumbnail with duration pill & active equalizer indicator
        Box(
            modifier = Modifier
                .width(114.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF0B0C10))
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(thumbModel)
                    .size(320)
                    .build(),
                imageLoader = AppImageLoader.get(context),
                contentDescription = episode.episodeTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (isActive) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.72f))
                        .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Now Playing",
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            if (video.durationMs > 0L) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Black.copy(alpha = 0.76f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = VideoMediaItem.formatDuration(video.durationMs),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = episode.episodeTitle,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = primaryText,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 13.sp
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Episode ${episode.episodeNumber}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (isActive) Color(0xFF38BDF8) else secondaryText,
                        fontSize = 11.sp,
                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    maxLines = 1
                )
                if (isActive) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
            if (showFolderPill && episode.folderLabel.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(cardFill)
                        .border(0.75.dp, cardBorder, RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = episode.folderLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = secondaryText,
                            fontSize = 9.5.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
