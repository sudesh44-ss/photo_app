package com.example.photo.ui.screens.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.zIndex
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.extensions.ExtensionPackManager
import com.example.photo.engine.extensions.LocalEpisodeGrouper
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.engine.extensions.LocalEpisodeItem
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel
import java.util.Locale

@Composable
fun BoxScope.LocalEpisodesExtensionOverlay(
    currentVideo: VideoMediaItem,
    allVideosPool: List<VideoMediaItem>,
    activeUriString: String,
    controlsVisible: Boolean,
    showOverlayAllowed: Boolean,
    onSelectVideo: (VideoMediaItem) -> Unit
) {
    val context = LocalContext.current
    val packManager = remember(context) { ExtensionPackManager.getInstance(context) }
    val packs by packManager.packs.collectAsState()
    val activePack = remember(packs) { packManager.getActiveVideoEpisodesPack() }
    val config = remember(activePack) { activePack?.let { packManager.readVideoEpisodesConfig(it) } }
    val seasonsMap = remember(config, currentVideo, allVideosPool) {
        val cfg = config ?: return@remember emptyMap()
        LocalEpisodeGrouper.group(currentVideo, allVideosPool, cfg)
    }
    val (prevEp, nextEp) = remember(seasonsMap, activeUriString) {
        LocalEpisodeGrouper.resolvePrevNext(seasonsMap, activeUriString)
    }
    var drawerOpen by remember { mutableStateOf(false) }

    val hasGroup = seasonsMap.values.any { it.isNotEmpty() }
    if (!hasGroup) return

    if (controlsVisible && showOverlayAllowed && !drawerOpen) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp)
                .zIndex(25f)
                .clip(CircleShape)
                .background(Color(0xD914161D))
                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.65f), CircleShape)
                .clickable { drawerOpen = true }
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.PlaylistPlay,
                contentDescription = "Episodes",
                tint = Color(0xFF38BDF8),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "Episodes",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            )
        }
    }

    if (drawerOpen) {
        LocalEpisodesSideDrawer(
            seasonsMap = seasonsMap,
            currentUriString = activeUriString,
            showNextPrevControls = config?.showNextPrevControls == true,
            prevEpisode = prevEp,
            nextEpisode = nextEp,
            onSelectEpisode = { episode ->
                drawerOpen = false
                onSelectVideo(episode.video)
            },
            onDismiss = { drawerOpen = false },
            modifier = Modifier.zIndex(45f)
        )
    }
}

@Composable
fun LocalEpisodesSideDrawer(
    seasonsMap: Map<Int, List<LocalEpisodeItem>>,
    currentUriString: String,
    showNextPrevControls: Boolean,
    prevEpisode: LocalEpisodeItem?,
    nextEpisode: LocalEpisodeItem?,
    onSelectEpisode: (LocalEpisodeItem) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val seasonNumbers = remember(seasonsMap) { seasonsMap.keys.toList().sorted() }
    val currentSeason = remember(seasonsMap, currentUriString) {
        seasonsMap.entries.firstOrNull { (_, eps) ->
            eps.any { it.video.uri.toString() == currentUriString }
        }?.key ?: seasonNumbers.firstOrNull() ?: 1
    }
    var selectedSeason by remember(seasonNumbers) { mutableIntStateOf(currentSeason) }
    LaunchedEffect(currentSeason) {
        if (currentSeason in seasonNumbers) {
            selectedSeason = currentSeason
        }
    }

    val activeEpisodes = seasonsMap[selectedSeason].orEmpty()
    val accentColor = Color(0xFF38BDF8)

    Box(modifier = modifier.fillMaxSize()) {
        // Dim scrim to dismiss drawer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable { onDismiss() }
        )

        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .widthIn(min = 260.dp, max = 330.dp)
                .fillMaxWidth(0.84f)
                .background(Color(0xEB101218))
                .border(
                    BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)
                )
                .clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp))
                .padding(top = 16.dp, bottom = 14.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Episodes list",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = Color.White.copy(alpha = 0.85f)
                    )
                }
            }

            // Season tabs (STRICTLY local seasons present on phone)
            if (seasonNumbers.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(seasonNumbers, key = { it }) { season ->
                        val isSelected = season == selectedSeason
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) accentColor.copy(alpha = 0.22f)
                                    else Color.White.copy(alpha = 0.08f)
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) accentColor else Color.White.copy(alpha = 0.14f),
                                    CircleShape
                                )
                                .clickable { selectedSeason = season }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Season $season",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (isSelected) accentColor else Color.White.copy(alpha = 0.8f),
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.sp
                                )
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Local Episode cards
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(activeEpisodes, key = { it.video.uri.toString() }) { ep ->
                    val isPlaying = ep.video.uri.toString() == currentUriString
                    val cardShape = RoundedCornerShape(14.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(cardShape)
                            .background(
                                if (isPlaying) accentColor.copy(alpha = 0.14f)
                                else Color.White.copy(alpha = 0.06f)
                            )
                            .border(
                                width = if (isPlaying) 1.5.dp else 1.dp,
                                color = if (isPlaying) accentColor else Color.White.copy(alpha = 0.10f),
                                shape = cardShape
                            )
                            .clickable { onSelectEpisode(ep) }
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val thumbModel = remember(ep.video.id, ep.video.uri, ep.video.filePath) {
                            MediaVideoThumbModel(
                                id = ep.video.id,
                                uri = ep.video.uri,
                                filePath = ep.video.filePath
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(88.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(Color.Black)
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(thumbModel)
                                    .size(320)
                                    .crossfade(false)
                                    .build(),
                                imageLoader = AppImageLoader.get(context),
                                contentDescription = ep.displayTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = ep.displayTitle,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = if (isPlaying) accentColor else Color.White,
                                    fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.SemiBold,
                                    fontSize = 13.sp
                                ),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val dur = formatEpDuration(ep.video.durationMs)
                            Text(
                                text = if (dur.isNotEmpty()) "Episode ${ep.episodeNumber} • $dur"
                                else "Episode ${ep.episodeNumber}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color.White.copy(alpha = 0.65f),
                                    fontSize = 11.sp
                                ),
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            if (showNextPrevControls && (prevEpisode != null || nextEpisode != null)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        enabled = prevEpisode != null,
                        onClick = { prevEpisode?.let(onSelectEpisode) },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Prev", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        enabled = nextEpisode != null,
                        onClick = { nextEpisode?.let(onSelectEpisode) },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Next", fontSize = 12.sp)
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun formatEpDuration(durationMs: Long): String {
    if (durationMs <= 0L) return ""
    val totalSec = durationMs / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}
