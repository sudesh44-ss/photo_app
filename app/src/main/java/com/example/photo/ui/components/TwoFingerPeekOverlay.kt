package com.example.photo.ui.components

import android.content.Context
import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.data.VideoMediaItem
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.LocalAppColors
import com.example.photo.util.AppImageLoader
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PeekQuickAction(val label: String) {
    SELECT("Select"),
    SHARE("Share"),
    HIDE("Hide"),
    DELETE("Delete")
}

data class PeekMediaPayload(
    val id: Long,
    val uri: Uri?,
    val filePath: String,
    val vaultFilePath: String? = null,
    val filename: String,
    val dateAddedMs: Long,
    val width: Int = 0,
    val height: Int = 0,
    val isVideo: Boolean = false,
    val durationMs: Long = 0L,
    val onSelect: (() -> Unit)? = null,
    val onShare: (() -> Unit)? = null,
    val onHide: (() -> Unit)? = null,
    val onDelete: (() -> Unit)? = null
) {
    val normalizedAspectRatio: Float
        get() = if (width > 0 && height > 0) {
            (width.toFloat() / height.toFloat()).coerceIn(0.62f, 1.55f)
        } else if (isVideo) {
            1.33f
        } else {
            1.0f
        }

    fun badgeText(): String = if (isVideo) {
        "Video • ${formatPeekDuration(durationMs)}"
    } else {
        "Photo"
    }

    fun formattedDate(): String {
        val normalized = when {
            dateAddedMs <= 0L -> return ""
            dateAddedMs < 10_000_000_000L -> dateAddedMs * 1000L
            else -> dateAddedMs
        }
        return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(normalized))
    }

    companion object {
        fun formatPeekDuration(durationMs: Long): String {
            val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L).toInt()
            val hrs = totalSeconds / 3600
            val mins = (totalSeconds % 3600) / 60
            val secs = totalSeconds % 60
            return if (hrs > 0) {
                String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
            } else {
                String.format(Locale.US, "%02d:%02d", mins, secs)
            }
        }

        fun fromScreenshotItem(
            item: ScreenshotItem,
            onSelect: (() -> Unit)? = null,
            onShare: (() -> Unit)? = null,
            onHide: (() -> Unit)? = null,
            onDelete: (() -> Unit)? = null
        ): PeekMediaPayload = PeekMediaPayload(
            id = item.id,
            uri = item.uri,
            filePath = item.filePath,
            vaultFilePath = item.vaultFilePath,
            filename = item.filename,
            dateAddedMs = item.dateAdded,
            width = item.width,
            height = item.height,
            isVideo = item.isVideo,
            durationMs = item.durationMs,
            onSelect = onSelect,
            onShare = onShare,
            onHide = onHide,
            onDelete = onDelete
        )

        fun fromVideoItem(
            video: VideoMediaItem,
            onSelect: (() -> Unit)? = null,
            onShare: (() -> Unit)? = null,
            onHide: (() -> Unit)? = null,
            onDelete: (() -> Unit)? = null
        ): PeekMediaPayload = PeekMediaPayload(
            id = video.id,
            uri = video.uri,
            filePath = video.filePath,
            vaultFilePath = null,
            filename = video.filename,
            dateAddedMs = video.dateAdded,
            width = video.width,
            height = video.height,
            isVideo = true,
            durationMs = video.durationMs,
            onSelect = onSelect,
            onShare = onShare,
            onHide = onHide,
            onDelete = onDelete
        )
    }
}

class TwoFingerPeekController {
    var activeTarget by mutableStateOf<PeekMediaPayload?>(null)
        private set

    var hoveredAction by mutableStateOf<PeekQuickAction?>(null)
        private set

    val isPeeking: Boolean
        get() = activeTarget != null

    internal val actionBoundsInRoot = mutableStateMapOf<PeekQuickAction, Rect>()

    fun beginPeek(target: PeekMediaPayload) {
        hoveredAction = null
        activeTarget = target
    }

    /**
     * Tracks finger movement in root window coordinates while holding so sliding onto
     * Select / Share / Hide / Delete highlights the target action. Returns newly entered action
     * (or null if unchanged / none) for single-shot haptic tick triggering.
     */
    fun updatePointerInRoot(pointInRoot: Offset): PeekQuickAction? {
        if (activeTarget == null) return null
        val matched = hitTestActionButton(pointInRoot, actionBoundsInRoot)
        if (matched != hoveredAction) {
            hoveredAction = matched
            return matched
        }
        return null
    }

    fun registerActionBounds(action: PeekQuickAction, bounds: Rect) {
        actionBoundsInRoot[action] = bounds
    }

    /**
     * Called when the user lifts all fingers: runs the highlighted quick action (if any)
     * and dismisses the Peek Preview overlay smoothly.
     */
    fun finishPeekGesture(): PeekQuickAction? {
        val target = activeTarget
        val selectedAction = hoveredAction
        dismiss()
        if (target != null && selectedAction != null) {
            executeAction(target, selectedAction)
        }
        return selectedAction
    }

    fun invokeActionAndDismiss(action: PeekQuickAction) {
        val target = activeTarget
        dismiss()
        if (target != null) {
            executeAction(target, action)
        }
    }

    fun dismiss() {
        activeTarget = null
        hoveredAction = null
        actionBoundsInRoot.clear()
    }

    private fun executeAction(target: PeekMediaPayload, action: PeekQuickAction) {
        when (action) {
            PeekQuickAction.SELECT -> target.onSelect?.invoke()
            PeekQuickAction.SHARE -> target.onShare?.invoke()
            PeekQuickAction.HIDE -> target.onHide?.invoke()
            PeekQuickAction.DELETE -> target.onDelete?.invoke()
        }
    }

    companion object {
        fun hitTestActionButton(
            pointInRoot: Offset,
            bounds: Map<PeekQuickAction, Rect>
        ): PeekQuickAction? {
            if (bounds.isEmpty()) return null
            // Expand hit target vertically slightly so downward slides feel forgiving
            val padPx = 14f
            return bounds.entries.firstOrNull { (_, rect) ->
                pointInRoot.x >= rect.left - padPx &&
                    pointInRoot.x <= rect.right + padPx &&
                    pointInRoot.y >= rect.top - padPx &&
                    pointInRoot.y <= rect.bottom + padPx
            }?.key
        }
    }
}

val LocalTwoFingerPeekController = compositionLocalOf<TwoFingerPeekController?> { null }

fun buildDefaultScreenshotPeekPayload(
    item: ScreenshotItem,
    context: Context,
    coordinator: MultiSelectCoordinator?,
    onSelectItem: () -> Unit
): PeekMediaPayload = PeekMediaPayload.fromScreenshotItem(
    item = item,
    onSelect = onSelectItem,
    onShare = { com.example.photo.util.ShareHelper.shareImages(context, listOf(item)) },
    onHide = { coordinator?.activeActions?.onHideLock?.invoke(setOf(item.id)) },
    onDelete = { coordinator?.activeActions?.onMoveToRecycleBin?.invoke(setOf(item.id)) }
)

@Composable
fun TwoFingerPeekOverlay(
    controller: TwoFingerPeekController,
    modifier: Modifier = Modifier
) {
    val payload = controller.activeTarget
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    val cardScale by animateFloatAsState(
        targetValue = if (payload != null) 1f else 0.88f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "twoFingerPeekCardScale"
    )

    AnimatedVisibility(
        visible = payload != null,
        enter = fadeIn(tween(140)),
        exit = fadeOut(tween(150)),
        modifier = modifier.fillMaxSize()
    ) {
        val activePayload = payload ?: return@AnimatedVisibility
        val scrimColor = if (colors.isDark) {
            Color.Black.copy(alpha = 0.68f)
        } else {
            Color.White.copy(alpha = 0.72f)
        }
        val cardSurface = if (colors.isDark) Color(0xF0111116) else Color(0xF8FFFFFF)
        val cardBorder = if (colors.isDark) Color(0x36FFFFFF) else Color(0x20000000)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(scrimColor)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth(0.88f)
                    .graphicsLayer {
                        scaleX = cardScale
                        scaleY = cardScale
                    }
            ) {
                // Floating Rounded Peek Preview Card
                val cardShape = RoundedCornerShape(24.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(cardSurface)
                        .border(1.dp, cardBorder, cardShape)
                ) {
                    // Compact Frosted Header Strip inside Card
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (colors.isDark) Color(0x14FFFFFF) else Color(0x0A000000)
                            )
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (activePayload.isVideo) Color(0xFF2563EB).copy(alpha = 0.22f)
                                    else if (colors.isDark) Color(0x24FFFFFF) else Color(0x14000000)
                                )
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (activePayload.isVideo) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = if (colors.isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                            Text(
                                text = activePayload.badgeText(),
                                color = if (activePayload.isVideo) {
                                    if (colors.isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8)
                                } else {
                                    colors.textPrimary
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activePayload.filename.ifBlank { "Media item" },
                                color = colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val dateStr = activePayload.formattedDate()
                            if (dateStr.isNotEmpty()) {
                                Text(
                                    text = dateStr,
                                    color = colors.textSecondary,
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Media Content Stage
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 440.dp)
                            .aspectRatio(activePayload.normalizedAspectRatio)
                            .background(if (colors.isDark) Color(0xFF070709) else Color(0xFFF3F4F6)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (activePayload.isVideo) {
                            PeekVideoPreviewSurface(
                                context = context,
                                videoUri = activePayload.vaultFilePath?.let { Uri.fromFile(File(it)) }
                                    ?: activePayload.uri,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            val model = remember(activePayload.id, activePayload.vaultFilePath, activePayload.uri) {
                                activePayload.vaultFilePath?.let { File(it) } ?: activePayload.uri
                            }
                            val request = remember(model) {
                                ImageRequest.Builder(context)
                                    .data(model)
                                    .size(AppImageLoader.VIEWER_PREWARM_WIDTH, AppImageLoader.VIEWER_PREWARM_HEIGHT)
                                    .allowHardware(true)
                                    .crossfade(false)
                                    .build()
                            }
                            AsyncImage(
                                model = request,
                                imageLoader = AppImageLoader.get(context),
                                contentDescription = activePayload.filename,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                // Floating Frosted Liquid Glass Quick-Action Strip Directly Beneath Card
                val dockShape = RoundedCornerShape(24.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .staticFrostedGlassBar(
                            shape = dockShape,
                            containerColor = if (colors.isDark) Color(0xEC16161B) else Color(0xF6FFFFFF),
                            borderColor = cardBorder
                        )
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val items = listOf(
                        PeekActionUi(PeekQuickAction.SELECT, Icons.Outlined.CheckCircle, false),
                        PeekActionUi(PeekQuickAction.SHARE, Icons.Outlined.Share, false),
                        PeekActionUi(PeekQuickAction.HIDE, Icons.Outlined.VisibilityOff, false),
                        PeekActionUi(PeekQuickAction.DELETE, Icons.Outlined.DeleteOutline, true)
                    )
                    items.forEach { spec ->
                        val isHovered = controller.hoveredAction == spec.action
                        val actionScale by animateFloatAsState(
                            targetValue = if (isHovered) 1.08f else 1f,
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "peekActionScale_${spec.action.name}"
                        )
                        val activeAccent = if (spec.isDestructive) {
                            Color(0xFFEF4444)
                        } else if (colors.isDark) {
                            Color(0xFF60A5FA)
                        } else {
                            Color(0xFF2563EB)
                        }
                        val itemBg = when {
                            isHovered && spec.isDestructive -> Color(0x33EF4444)
                            isHovered -> activeAccent.copy(alpha = 0.22f)
                            else -> Color.Transparent
                        }
                        val tintColor = when {
                            spec.isDestructive -> Color(0xFFEF4444)
                            isHovered -> activeAccent
                            else -> colors.textPrimary
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .graphicsLayer {
                                    scaleX = actionScale
                                    scaleY = actionScale
                                }
                                .onGloballyPositioned { coords ->
                                    controller.registerActionBounds(spec.action, coords.boundsInRoot())
                                }
                                .clip(RoundedCornerShape(16.dp))
                                .background(itemBg)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    controller.invokeActionAndDismiss(spec.action)
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = spec.icon,
                                contentDescription = spec.action.label,
                                tint = tintColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = spec.action.label,
                                color = tintColor,
                                fontSize = 11.sp,
                                fontWeight = if (isHovered) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class PeekActionUi(
    val action: PeekQuickAction,
    val icon: ImageVector,
    val isDestructive: Boolean
)

@OptIn(UnstableApi::class)
@Composable
private fun PeekVideoPreviewSurface(
    context: Context,
    videoUri: Uri?,
    modifier: Modifier = Modifier
) {
    if (videoUri == null) return
    val exoPlayer = remember(videoUri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUri))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.stop()
            exoPlayer.release()
        }
    }

    AndroidView(
        factory = { ctx ->
            com.example.photo.engine.player.UniversalPlayerFactory.inflateTexturePlayerView(
                context = ctx,
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            ).apply {
                player = exoPlayer
            }
        },
        update = { view ->
            if (view.player !== exoPlayer) {
                view.player = exoPlayer
            }
        },
        modifier = modifier
    )
}
