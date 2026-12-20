package com.example.photo.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.photo.data.VideoMediaItem
import com.example.photo.util.AppImageLoader
import com.example.photo.util.MediaVideoThumbModel
import kotlinx.coroutines.delay

/**
 * First-Time Minimalist Reels Onboarding Overlay shown once (`hasSeenReelsOnboarding == false`)
 * over the paused first frame, dissolving smoothly when the user taps `Get Started`.
 */
@Composable
fun ReelsOnboardingOverlay(
    visible: Boolean,
    previewVideos: List<VideoMediaItem>,
    onGetStartedClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260)),
        exit = fadeOut(tween(300)) + scaleOut(targetScale = 1.04f, animationSpec = tween(300)),
        modifier = modifier
    ) {
        val leftEntrance = remember { Animatable(0f) }
        val rightEntrance = remember { Animatable(0f) }
        LaunchedEffect(visible) {
            if (visible) {
                leftEntrance.snapTo(0f)
                rightEntrance.snapTo(0f)
                leftEntrance.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
            }
        }
        LaunchedEffect(visible) {
            if (visible) {
                delay(90L)
                rightEntrance.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
            }
        }

        val parallaxTransition = rememberInfiniteTransition(label = "reelsBentoParallax")
        val driftFraction by parallaxTransition.animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bentoDrift"
        )
        val ctaPulse by parallaxTransition.animateFloat(
            initialValue = 1f,
            targetValue = 1.03f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "ctaPulse"
        )

        val colLeftVideos = remember(previewVideos) {
            listOfNotNull(
                previewVideos.getOrNull(0),
                previewVideos.getOrNull(2),
                previewVideos.getOrNull(4)
            )
        }
        val colRightVideos = remember(previewVideos) {
            listOfNotNull(
                previewVideos.getOrNull(1),
                previewVideos.getOrNull(3),
                previewVideos.getOrNull(5)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF000000))
        ) {
            // 2-Column Staggered Vertical Bento Video Preview Cards
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer {
                            translationY = ((1f - leftEntrance.value) * 76.dp.toPx()) + (driftFraction * 8.dp.toPx())
                            alpha = leftEntrance.value.coerceIn(0f, 1f)
                        }
                ) {
                    repeat(3) { idx ->
                        val item = colLeftVideos.getOrNull(idx)
                        BentoPreviewCard(
                            video = item,
                            aspect = if (idx == 0) 0.70f else 0.82f,
                            context = context
                        )
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 34.dp)
                        .graphicsLayer {
                            translationY = ((1f - rightEntrance.value) * 96.dp.toPx()) - (driftFraction * 8.dp.toPx())
                            alpha = rightEntrance.value.coerceIn(0f, 1f)
                        }
                ) {
                    repeat(3) { idx ->
                        val item = colRightVideos.getOrNull(idx)
                        BentoPreviewCard(
                            video = item,
                            aspect = if (idx == 1) 0.68f else 0.84f,
                            context = context
                        )
                    }
                }
            }

            // Bottom Dark-Glass Vignette Gradient for Razor-Sharp Typography
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color(0x28000000),
                            0.42f to Color(0x70000000),
                            0.68f to Color(0xDE000000),
                            1.0f to Color(0xFA000000)
                        )
                    )
            )

            // Finalized Minimalist English Headline + Glowing Frosted Liquid Glass CTA
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 28.dp, vertical = 40.dp)
            ) {
                Text(
                    text = "Reels, for your local videos.",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        color = Color.White,
                        fontSize = 28.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    textAlign = TextAlign.Center
                )

                Surface(
                    shape = CircleShape,
                    color = Color(0x36FFFFFF),
                    border = BorderStroke(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            listOf(Color(0x99FFFFFF), Color(0x38FFFFFF))
                        )
                    ),
                    shadowElevation = 16.dp,
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = ctaPulse
                            scaleY = ctaPulse
                        }
                        .clip(CircleShape)
                        .clickable(onClick = onGetStartedClick)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = "Get Started",
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.5.sp
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BentoPreviewCard(
    video: VideoMediaItem?,
    aspect: Float,
    context: android.content.Context
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF151821), Color(0xFF0C0E13))
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
    ) {
        if (video != null) {
            val thumbModel = remember(video.id, video.uri, video.filePath) {
                MediaVideoThumbModel(video.id, video.uri, video.filePath)
            }
            AsyncImage(
                model = ImageRequest.Builder(context).data(thumbModel).size(420).build(),
                imageLoader = AppImageLoader.get(context),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
