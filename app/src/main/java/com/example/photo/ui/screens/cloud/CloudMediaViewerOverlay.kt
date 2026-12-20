package com.example.photo.ui.screens.cloud

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.photo.data.MediaRepository
import com.example.photo.engine.cloud.CloudImageLoader
import com.example.photo.engine.db.dao.CloudAlbumSummary
import com.example.photo.engine.db.dao.CloudMediaEntity
import com.example.photo.engine.db.dao.DetectedCloudPersonInMedia
import com.example.photo.ui.components.SwipeToDismissMediaContainer
import com.example.photo.ui.components.ThumbnailBoundsRegistry
import com.example.photo.ui.screens.viewer.AmbientEdgeLightOverlay
import com.example.photo.ui.screens.viewer.HeartBurstOverlay
import com.example.photo.ui.screens.viewer.HeartCollectorDock
import com.example.photo.ui.screens.viewer.NeonHeartRippleOverlay
import com.example.photo.ui.screens.viewer.rememberHeartCollectorState
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import com.example.photo.util.CloudMediaThumbModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen Google Photos Cloud Stream Viewer supporting pinch-to-zoom, horizontal swipe,
 * cloud video handoff, and the scrollable Google Photos-style bottom Info Sheet
 * (`People` + `Albums` + `Cloud Details`).
 */
@Composable
fun CloudMediaViewerOverlay(
    items: List<CloudMediaEntity>,
    initialMediaId: Long,
    accountEmail: String,
    onLoadPeopleInMedia: suspend (Long) -> List<DetectedCloudPersonInMedia>,
    onLoadAlbumsForMedia: suspend (CloudMediaEntity) -> List<CloudAlbumSummary>,
    onDownloadClick: (CloudMediaEntity) -> Unit,
    onShareClick: (CloudMediaEntity) -> Unit = {},
    onRefreshMediaUrl: suspend (CloudMediaEntity) -> String? = { null },
    onMoveToRecycleBinClick: (CloudMediaEntity) -> Unit,
    onToggleFavorite: (CloudMediaEntity, Boolean) -> Unit = { _, _ -> },
    onPlayCloudVideo: (CloudMediaEntity) -> Unit,
    onPersonClick: (Long) -> Unit,
    onAlbumClick: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val scope = rememberCoroutineScope()
    val ambientLightEffectEnabled by remember(context) {
        MediaRepository.getInstance(context).userPreferencesRepository.ambientLightEffectEnabledFlow
    }.collectAsState(initial = true)
    val neonHeartRippleEnabled by remember(context) {
        MediaRepository.getInstance(context).userPreferencesRepository.neonHeartRippleEnabledFlow
    }.collectAsState(initial = true)
    var heartBurstToken by remember { mutableIntStateOf(0) }
    var heartBurstOriginInRoot by remember { mutableStateOf<Offset?>(null) }
    val heartCollectorState = rememberHeartCollectorState()
    var rootBoxCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val canvasBg = if (isDark) Color.Black else Color(0xFFF4F5F7)
    val glassBg = if (isDark) Color(0xCC121216) else Color(0xFFFFFFFF)
    val borderCol = if (isDark) Color(0x2EFFFFFF) else Color(0x18000000)

    val initialIdx = remember(items, initialMediaId) {
        items.indexOfFirst { it.id == initialMediaId }.coerceAtLeast(0)
    }
    if (items.isEmpty()) {
        onClose()
        return
    }
    val pagerState = rememberPagerState(initialPage = initialIdx) { items.size }
    val current = items.getOrElse(pagerState.currentPage) { items.first() }
    val scrollState = rememberScrollState()

    var detectedPeople by remember(current.id) { mutableStateOf<List<DetectedCloudPersonInMedia>>(emptyList()) }
    var containingAlbums by remember(current.id) { mutableStateOf<List<CloudAlbumSummary>>(emptyList()) }
    var scale by remember(current.id) { mutableFloatStateOf(1f) }
    var offset by remember(current.id) { mutableStateOf(Offset.Zero) }
    var refreshedUrlsById by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var activeCloudIntrinsicSize by remember(current.id) {
        mutableStateOf(
            if (current.width > 0 && current.height > 0) {
                Size(current.width.toFloat(), current.height.toFloat())
            } else {
                Size.Zero
            }
        )
    }

    var lastObservedCloudFavId by remember { mutableStateOf(current.id) }
    var lastObservedCloudFavState by remember { mutableStateOf(current.isFavorite) }
    LaunchedEffect(current.id, current.isFavorite) {
        if (lastObservedCloudFavId == current.id && !lastObservedCloudFavState && current.isFavorite) {
            heartBurstToken += 1
        }
        lastObservedCloudFavId = current.id
        lastObservedCloudFavState = current.isFavorite
    }

    LaunchedEffect(current.id) {
        scrollState.scrollTo(0)
        detectedPeople = onLoadPeopleInMedia(current.id)
        containingAlbums = onLoadAlbumsForMedia(current)
    }

    BackHandler(onBack = onClose)

    val resolvedCurrentUrl = remember(current.id, current.cachedBaseUrl, current.isVideo, refreshedUrlsById) {
        val refreshed = refreshedUrlsById[current.id]
        if (!refreshed.isNullOrBlank()) {
            current.copy(cachedBaseUrl = refreshed).let {
                if (it.isVideo) it.thumbnailUrl(1080) else it.viewerStreamUrl(2048)
            }
        } else {
            if (current.isVideo) current.thumbnailUrl(1080) else current.viewerStreamUrl(2048)
        }
    }
    val activeCloudModel = remember(current.ownerSubId, current.mediaItemId, resolvedCurrentUrl) {
        CloudMediaThumbModel(
            ownerSubId = current.ownerSubId,
            mediaItemId = current.mediaItemId,
            imageUrl = resolvedCurrentUrl
        )
    }

    SwipeToDismissMediaContainer(
        backdropColor = canvasBg,
        isGestureAllowed = { scale <= 1.02f && scrollState.value == 0 },
        getActiveMediaKey = { ThumbnailBoundsRegistry.cloudMediaKey(current.id) },
        getActiveMediaModel = { activeCloudModel },
        getActiveMediaDescription = { current.filename },
        getActiveIntrinsicSize = { activeCloudIntrinsicSize },
        onDismissComplete = onClose
    ) { dismissController, dismissGestureModifier, viewportTrackerModifier ->
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootBoxCoordinates = it }
            .then(dismissGestureModifier)
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val viewportHeight = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState, enabled = !dismissController.isInteractingOrDismissing)
            ) {
                // Full-Screen Viewport Hero (100% height) — Details appear below the fold on scroll
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(viewportHeight)
                        .then(viewportTrackerModifier),
                    contentAlignment = Alignment.Center
                ) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = scale <= 1.02f && !dismissController.isInteractingOrDismissing,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = if (dismissController.isInteractingOrDismissing) 0f else 1f
                        }
                ) { page ->
                    val media = items[page]
                    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
                        val newScale = (scale * zoomChange).coerceIn(1f, 5f)
                        scale = newScale
                        offset = if (newScale > 1.02f) offset + panChange else Offset.Zero
                    }
                    var pageCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { pageCoords = it }
                            .pointerInput(media.id, media.isFavorite) {
                                detectTapGestures(
                                    onDoubleTap = { tapOffset ->
                                        if (scale > 1.05f) {
                                            scale = 1f
                                            offset = Offset.Zero
                                        } else if (!media.isFavorite) {
                                            val root = rootBoxCoordinates
                                            val pc = pageCoords
                                            heartBurstOriginInRoot = if (root != null && pc != null && root.isAttached && pc.isAttached) {
                                                root.localPositionOf(pc, tapOffset)
                                            } else {
                                                null
                                            }
                                            onToggleFavorite(media, true)
                                        } else {
                                            scale = 2.4f
                                        }
                                    }
                                )
                            }
                            .transformable(
                                state = transformState,
                                canPan = { scale > 1.02f }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        val updatedBase = refreshedUrlsById[media.id] ?: media.cachedBaseUrl
                        val effectiveMedia = if (updatedBase != media.cachedBaseUrl) media.copy(cachedBaseUrl = updatedBase) else media
                        var useFallbackThumb by remember(media.id, updatedBase) { mutableStateOf(false) }
                        var isLoadingHighRes by remember(media.id, updatedBase) { mutableStateOf(true) }
                        var didAttemptRefresh by remember(media.id) { mutableStateOf(false) }

                        val streamUrl = if (useFallbackThumb) {
                            effectiveMedia.thumbnailUrl(600)
                        } else if (effectiveMedia.isVideo) {
                            effectiveMedia.thumbnailUrl(1080)
                        } else {
                            effectiveMedia.viewerStreamUrl(2048)
                        }
                        val model = remember(effectiveMedia.ownerSubId, effectiveMedia.mediaItemId, streamUrl) {
                            CloudMediaThumbModel(
                                ownerSubId = effectiveMedia.ownerSubId,
                                mediaItemId = effectiveMedia.mediaItemId,
                                imageUrl = streamUrl
                            )
                        }
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(model)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .build(),
                            imageLoader = CloudImageLoader.get(context),
                            contentDescription = media.filename,
                            contentScale = ContentScale.Fit,
                            onLoading = { isLoadingHighRes = true },
                            onSuccess = { state ->
                                isLoadingHighRes = false
                                val s = state.painter.intrinsicSize
                                if (s.width > 0f && s.height > 0f && page == pagerState.currentPage) {
                                    activeCloudIntrinsicSize = s
                                }
                            },
                            onError = {
                                isLoadingHighRes = false
                                if (!didAttemptRefresh && !media.isVideo) {
                                    didAttemptRefresh = true
                                    scope.launch {
                                        val refreshed = onRefreshMediaUrl(media)
                                        if (!refreshed.isNullOrBlank()) {
                                            refreshedUrlsById = refreshedUrlsById + (media.id to refreshed)
                                        } else {
                                            useFallbackThumb = true
                                        }
                                    }
                                } else {
                                    useFallbackThumb = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = if (page == pagerState.currentPage) scale else 1f
                                    scaleY = if (page == pagerState.currentPage) scale else 1f
                                    translationX = if (page == pagerState.currentPage) offset.x else 0f
                                    translationY = if (page == pagerState.currentPage) offset.y else 0f
                                }
                        )
                        if (isLoadingHighRes && !useFallbackThumb) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.5.dp,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }

                        if (media.isVideo) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                    .clickable { onPlayCloudVideo(media) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play Cloud Video",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                }

                // Floating Top Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .graphicsLayer { alpha = dismissController.chromeAlpha }
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.62f))
                            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Close",
                            tint = Color.White
                        )
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.62f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.CloudDone, contentDescription = null, tint = Color(0xFF4ADE80), modifier = Modifier.size(14.dp))
                        Text(
                            text = accountEmail,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Google Photos-Style Bottom Info Drawer
            if (!dismissController.isInteractingOrDismissing) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = dismissController.chromeAlpha }
                    .background(canvasBg)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Quick Actions Row (Favorite + Download + Share + Info + Delete)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    var cloudFavAnchorInRoot by remember { mutableStateOf<Offset?>(null) }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(glassBg)
                            .border(1.dp, borderCol, CircleShape)
                            .onGloballyPositioned { coords ->
                                val root = rootBoxCoordinates
                                if (root != null && root.isAttached && coords.isAttached) {
                                    cloudFavAnchorInRoot = root.localPositionOf(
                                        coords,
                                        Offset(coords.size.width / 2f, coords.size.height / 2f)
                                    )
                                }
                            }
                            .clickable {
                                val nextFav = !current.isFavorite
                                if (nextFav) {
                                    heartBurstOriginInRoot = cloudFavAnchorInRoot
                                }
                                onToggleFavorite(current, nextFav)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (current.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (current.isFavorite) "Remove Favorite" else "Favorite",
                            tint = if (current.isFavorite) Color(0xFFFF4D8D) else colors.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(glassBg)
                            .border(1.dp, borderCol, CircleShape)
                            .clickable { onDownloadClick(current) }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.CloudDownload, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Download", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(glassBg)
                            .border(1.dp, borderCol, CircleShape)
                            .clickable { onShareClick(current) }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share", color = colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(glassBg)
                            .border(1.dp, borderCol, CircleShape)
                            .clickable {
                                scope.launch { scrollState.animateScrollTo(scrollState.maxValue) }
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = "Info", tint = colors.textPrimary, modifier = Modifier.size(16.dp))
                    }

                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(glassBg)
                            .border(1.dp, borderCol, CircleShape)
                            .clickable {
                                onMoveToRecycleBinClick(current)
                                if (items.size <= 1) onClose()
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = Color(0xFFFF6B6B), modifier = Modifier.size(16.dp))
                    }
                }

                // 1. People Section (when detected faces exist)
                if (detectedPeople.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "People",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(detectedPeople, key = { it.personId }) { person ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .width(68.dp)
                                        .clickable {
                                            onClose()
                                            onPersonClick(person.personId)
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(CircleShape)
                                            .background(glassBg)
                                            .border(1.dp, borderCol, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val avFile = File(person.avatarPath)
                                        if (avFile.exists()) {
                                            AsyncImage(
                                                model = avFile,
                                                imageLoader = AppImageLoader.get(context),
                                                contentDescription = person.name ?: "Person",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        } else {
                                            Icon(Icons.Outlined.Person, contentDescription = null, tint = colors.textSecondary)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(5.dp))
                                    Text(
                                        text = person.name?.takeIf { it.isNotBlank() } ?: "Add a name",
                                        color = if (person.name.isNullOrBlank()) colors.textSecondary else colors.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Albums Section
                if (containingAlbums.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Albums",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(containingAlbums, key = { it.albumName }) { album ->
                                Column(
                                    modifier = Modifier
                                        .width(82.dp)
                                        .clickable {
                                            onClose()
                                            onAlbumClick(album.albumName)
                                        }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(glassBg)
                                            .border(1.dp, borderCol, RoundedCornerShape(14.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val coverModel = CloudMediaThumbModel(
                                            ownerSubId = album.coverMedia.ownerSubId,
                                            mediaItemId = album.coverMedia.mediaItemId,
                                            imageUrl = album.coverMedia.thumbnailUrl(320)
                                        )
                                        AsyncImage(
                                            model = ImageRequest.Builder(context)
                                                .data(coverModel)
                                                .diskCachePolicy(CachePolicy.DISABLED)
                                                .memoryCachePolicy(CachePolicy.ENABLED)
                                                .build(),
                                            imageLoader = AppImageLoader.get(context),
                                            contentDescription = album.albumName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(5.dp))
                                    Text(
                                        text = album.albumName,
                                        color = colors.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${album.itemCount} ${if (album.itemCount == 1) "item" else "items"}",
                                        color = colors.textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = borderCol)

                // 3. Cloud Details Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(glassBg)
                        .border(1.dp, borderCol, RoundedCornerShape(18.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Outlined.Info, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Cloud Details",
                            color = colors.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    CloudMetaLine("Account", "Backed up • $accountEmail")
                    CloudMetaLine("Filename", current.filename)
                    CloudMetaLine(
                        "Date",
                        SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()).format(Date(current.createTimeMs))
                    )
                    if (current.width > 0 && current.height > 0) {
                        CloudMetaLine("Resolution", "${current.width} × ${current.height}")
                    }
                    CloudMetaLine("Storage Footprint", "0 MB local (Cloud Stream)")
                }
            }
            }
        }
        }

        AmbientEdgeLightOverlay(
            triggerToken = heartBurstToken,
            enabled = ambientLightEffectEnabled,
            modifier = Modifier.zIndex(48f)
        )
        HeartBurstOverlay(
            burstToken = heartBurstToken,
            burstOriginInRoot = heartBurstOriginInRoot,
            isFavorite = current.isFavorite,
            ambientLightEffectEnabled = ambientLightEffectEnabled,
            onToggleFavoriteFromPill = {
                onToggleFavorite(current, !current.isFavorite)
            },
            showSettledPill = !dismissController.isInteractingOrDismissing,
            pillBottomPaddingDp = 28,
            modifier = Modifier.zIndex(49f)
        )
        NeonHeartRippleOverlay(
            burstToken = heartBurstToken,
            burstOriginInRoot = heartBurstOriginInRoot,
            isFavorite = current.isFavorite,
            enabled = neonHeartRippleEnabled,
            onToggleFavoriteFromPill = {
                onToggleFavorite(current, !current.isFavorite)
            },
            showSettledPill = !ambientLightEffectEnabled && !dismissController.isInteractingOrDismissing,
            pillBottomPaddingDp = 28,
            collectorState = heartCollectorState,
            collectorBottomPaddingDp = 76,
            modifier = Modifier.zIndex(50f)
        )
        if (!dismissController.isInteractingOrDismissing) {
            HeartCollectorDock(
                state = heartCollectorState,
                bottomPaddingDp = 76,
                modifier = Modifier.zIndex(51f)
            )
        }
    }
    }
}

@Composable
private fun CloudMetaLine(label: String, value: String) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = colors.textSecondary,
            fontSize = 12.sp,
            modifier = Modifier.width(120.dp)
        )
        Text(
            text = value,
            color = colors.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
