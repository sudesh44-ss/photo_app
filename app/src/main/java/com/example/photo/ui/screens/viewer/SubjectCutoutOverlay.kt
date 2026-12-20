package com.example.photo.ui.screens.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.viewer.SubjectCutoutResult
import com.example.photo.ui.components.glimpseUriDragSource

/**
 * Interactive Frosted Liquid Glass Sticker Cutout Overlay rendered above the photo
 * when the user long-presses on a subject in Single-Photo Viewer (`ViewerScreen`).
 */
@Composable
fun SubjectCutoutOverlay(
    visible: Boolean,
    isExtracting: Boolean,
    cutoutResult: SubjectCutoutResult?,
    onCopySticker: (SubjectCutoutResult) -> Unit,
    onSaveSticker: (SubjectCutoutResult) -> Unit,
    onShareSticker: (SubjectCutoutResult) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(180)),
        modifier = modifier.fillMaxSize()
    ) {
        var lifted by remember(cutoutResult) { mutableStateOf(false) }
        LaunchedEffect(cutoutResult) {
            if (cutoutResult != null) lifted = true
        }

        val scale by animateFloatAsState(
            targetValue = if (lifted) 1.06f else 0.94f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
            label = "sticker_lift_scale"
        )

        val shimmerTransition = rememberInfiniteTransition(label = "sticker_glow")
        val glowAlpha by shimmerTransition.animateFloat(
            initialValue = 0.28f,
            targetValue = 0.72f,
            animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
            label = "sticker_glow_alpha"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            if (isExtracting && cutoutResult == null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color(0xE8121318))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = "Lifting subject...",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            } else if (cutoutResult != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 28.dp, vertical = 96.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                        }
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    Color(0xFF38BDF8).copy(alpha = glowAlpha * 0.25f),
                                    Color.Transparent
                                )
                            )
                        )
                        .border(
                            width = 1.5.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = glowAlpha),
                                    Color(0xFF38BDF8).copy(alpha = glowAlpha),
                                    Color(0xFFA78BFA).copy(alpha = glowAlpha)
                                )
                            ),
                            shape = RoundedCornerShape(24.dp)
                        )
                        .glimpseUriDragSource(
                            uris = listOf(cutoutResult.contentUri),
                            label = "Glimpse Sticker",
                            previewBitmap = cutoutResult.cutoutBitmap.asImageBitmap(),
                            enabled = true
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = cutoutResult.cutoutBitmap.asImageBitmap(),
                        contentDescription = "Extracted subject sticker",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(0.86f)
                    )
                }

                // Floating Frosted Liquid Glass Sticker Action Dock
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 22.dp)
                        .clip(CircleShape)
                        .background(Color(0xF0111218))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CutoutPillAction(
                        icon = Icons.Outlined.ContentCopy,
                        label = "Copy Sticker",
                        onClick = { onCopySticker(cutoutResult) }
                    )
                    CutoutPillAction(
                        icon = Icons.Outlined.Download,
                        label = "Save PNG",
                        onClick = { onSaveSticker(cutoutResult) }
                    )
                    CutoutPillAction(
                        icon = Icons.Outlined.Share,
                        label = "Share",
                        onClick = { onShareSticker(cutoutResult) }
                    )
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close cutout",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CutoutPillAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        )
    }
}
