package com.example.photo.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.example.photo.R
import com.example.photo.engine.player.GlimpsePlaybackService
import com.example.photo.engine.player.NanoPlaybackSnapshot
import com.example.photo.engine.player.NanoPlaybackStateStore
import com.example.photo.engine.player.NanoWidgetThemeStyle
import java.io.File

/**
 * Built-in `2x1` / `1x2` **Nano Music Player** Stadium Pill AppWidget (`Jetpack Glance`)
 * matching `101489.jpg` in both crisp Light (`#F5F5F7`) and AMOLED Frosted Dark (`#161618`) modes.
 */
class NanoMusicGlanceWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(
        setOf(
            DpSize(110.dp, 48.dp),
            DpSize(180.dp, 64.dp),
            DpSize(250.dp, 72.dp)
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = NanoPlaybackStateStore.loadSnapshot(context)
        val circularArtBitmap = loadCircularDiscBitmap(snapshot.artworkFilePath)

        provideContent {
            GlanceTheme {
                NanoMusicPillWidgetContent(
                    snapshot = snapshot,
                    circularArtBitmap = circularArtBitmap
                )
            }
        }
    }
}

@Composable
private fun NanoMusicPillWidgetContent(
    snapshot: NanoPlaybackSnapshot,
    circularArtBitmap: Bitmap?
) {
    val size = LocalSize.current
    val isDark = snapshot.widgetThemeStyle == NanoWidgetThemeStyle.DARK
    val pillBackgroundRes = if (isDark) R.drawable.nano_pill_dark_bg else R.drawable.nano_pill_light_bg
    val discRingRes = if (isDark) R.drawable.nano_disc_ring_dark else R.drawable.nano_disc_ring_light
    val titleColor = if (isDark) Color(0xFFF5F5F7) else Color(0xFF141416)
    val subtitleColor = if (isDark) Color(0xFF9E9EA8) else Color(0xFF6B6B76)
    val controlIconTint = ColorProvider(if (isDark) Color(0xFFFFFFFF) else Color(0xFF111114))
    val likedHeartTint = ColorProvider(Color(0xFFFF3B30))
    val showCenterMetadata = size.width >= 165.dp

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .padding(2.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(60.dp)
                .background(ImageProvider(pillBackgroundRes))
                .cornerRadius(50.dp)
                .padding(horizontal = 9.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left Circular Disc / Album Artwork -> opens Glimpse Player on tap
            Box(
                modifier = GlanceModifier
                    .size(44.dp)
                    .background(ImageProvider(discRingRes))
                    .cornerRadius(22.dp)
                    .clickable(actionRunCallback<OpenNanoPlayerAction>()),
                contentAlignment = Alignment.Center
            ) {
                if (circularArtBitmap != null) {
                    Image(
                        provider = ImageProvider(circularArtBitmap),
                        contentDescription = "Open player",
                        contentScale = ContentScale.Crop,
                        modifier = GlanceModifier
                            .size(40.dp)
                            .cornerRadius(20.dp)
                    )
                } else {
                    Image(
                        provider = ImageProvider(R.drawable.ic_nano_vinyl_disc),
                        contentDescription = "Open player",
                        modifier = GlanceModifier.size(34.dp)
                    )
                }
            }

            if (showCenterMetadata) {
                // Center Title & Subtitle Area -> opens Glimpse Player (never intercepts Play/Pause)
                Column(
                    modifier = GlanceModifier
                        .defaultWeight()
                        .padding(horizontal = 8.dp)
                        .clickable(actionRunCallback<OpenNanoPlayerAction>()),
                    horizontalAlignment = Alignment.Start,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = snapshot.title.ifBlank { "Glimpse Audio" },
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(titleColor),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = if (snapshot.isPlaying) {
                            "Playing • ${snapshot.sourceLabel}"
                        } else {
                            snapshot.artist.ifBlank { snapshot.sourceLabel }
                        },
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(subtitleColor),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Normal
                        )
                    )
                }

                // Distinct Like (Heart), Previous, and Next controls
                Box(
                    modifier = GlanceModifier
                        .size(28.dp)
                        .cornerRadius(14.dp)
                        .clickable(actionRunCallback<ToggleNanoLikeAction>()),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(
                            if (snapshot.isLiked) R.drawable.ic_heart_filled else R.drawable.ic_app_heart
                        ),
                        contentDescription = if (snapshot.isLiked) "Unlike" else "Like",
                        colorFilter = ColorFilter.tint(
                            if (snapshot.isLiked) likedHeartTint else controlIconTint
                        ),
                        modifier = GlanceModifier.size(16.dp)
                    )
                }
                Box(
                    modifier = GlanceModifier
                        .size(28.dp)
                        .cornerRadius(14.dp)
                        .clickable(actionRunCallback<PreviousNanoTrackAction>()),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_pip_prev),
                        contentDescription = "Previous",
                        colorFilter = ColorFilter.tint(controlIconTint),
                        modifier = GlanceModifier.size(16.dp)
                    )
                }
                Box(
                    modifier = GlanceModifier
                        .size(28.dp)
                        .cornerRadius(14.dp)
                        .clickable(actionRunCallback<NextNanoTrackAction>()),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        provider = ImageProvider(R.drawable.ic_pip_next),
                        contentDescription = "Next",
                        colorFilter = ColorFilter.tint(controlIconTint),
                        modifier = GlanceModifier.size(16.dp)
                    )
                }
            } else {
                Spacer(modifier = GlanceModifier.defaultWeight())
            }

            // Right Glowing Play/Pause Button -> instant MediaController / FGS toggle
            Box(
                modifier = GlanceModifier
                    .size(44.dp)
                    .background(ImageProvider(R.drawable.nano_play_glow_bg))
                    .cornerRadius(22.dp)
                    .clickable(actionRunCallback<ToggleNanoPlayAction>()),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    provider = ImageProvider(
                        if (snapshot.isPlaying) R.drawable.ic_nano_pause else R.drawable.ic_nano_play
                    ),
                    contentDescription = if (snapshot.isPlaying) "Pause" else "Play",
                    modifier = GlanceModifier.size(20.dp)
                )
            }
        }
    }
}

class ToggleNanoPlayAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        GlimpsePlaybackService.togglePlayFromWidget(context)
        runCatching { NanoMusicGlanceWidget().update(context, glanceId) }
    }
}

class PreviousNanoTrackAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        GlimpsePlaybackService.skipPreviousFromWidget(context)
        runCatching { NanoMusicGlanceWidget().update(context, glanceId) }
    }
}

class NextNanoTrackAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        GlimpsePlaybackService.skipNextFromWidget(context)
        runCatching { NanoMusicGlanceWidget().update(context, glanceId) }
    }
}

class ToggleNanoLikeAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        GlimpsePlaybackService.toggleLikeFromWidget(context)
        runCatching { NanoMusicGlanceWidget().update(context, glanceId) }
    }
}

class CycleNanoSourceAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        GlimpsePlaybackService.cycleSourceFromWidget(context)
        runCatching { NanoMusicGlanceWidget().update(context, glanceId) }
    }
}

class OpenNanoPlayerAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val intent = GlimpsePlaybackService.buildOpenPlayerIntent(context)
        runCatching { context.startActivity(intent) }
    }
}

private fun loadCircularDiscBitmap(path: String): Bitmap? {
    if (path.isBlank()) return null
    val file = File(path)
    if (!file.exists() || file.length() <= 0L) return null
    val raw = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull() ?: return null
    val sizePx = 128
    val scaled = Bitmap.createScaledBitmap(raw, sizePx, sizePx, true)
    if (scaled !== raw) raw.recycle()

    val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }
    val radius = sizePx / 2f
    canvas.drawCircle(radius, radius, radius, paint)

    val spindlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(190, 255, 255, 255)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }
    canvas.drawCircle(radius, radius, 12f, spindlePaint)
    scaled.recycle()
    return output
}
