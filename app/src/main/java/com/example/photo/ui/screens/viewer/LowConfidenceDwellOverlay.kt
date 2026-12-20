package com.example.photo.ui.screens.viewer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.ai.NormalizedFaceBounds
import com.example.photo.engine.db.dao.LowConfidenceFaceNudge
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

internal object LowConfidenceDwellLogic {
    const val DWELL_DELAY_MS = 2_000L
    const val MAX_CONFIDENCE_INCLUSIVE = 25

    fun shouldTriggerLowConfidenceDwell(
        nudge: LowConfidenceFaceNudge?,
        isVideo: Boolean,
        isFullScreen: Boolean,
        isTransformed: Boolean,
        isOverlayOpen: Boolean,
        maxConfidenceInclusive: Int = MAX_CONFIDENCE_INCLUSIVE
    ): Boolean {
        if (isVideo || isFullScreen || isTransformed || isOverlayOpen) return false
        if (nudge == null) return false
        if (nudge.isUserVerified || nudge.isNudgeDismissed) return false
        return nudge.confidencePercent <= maxConfidenceInclusive
    }
}

/**
 * Proactive 2-Second Low-Confidence Face Dwell Popup rendered `12.dp` above the
 * Single-Photo Viewer bottom action bar in Frosted Liquid Glass styling.
 */
@Composable
fun LowConfidenceDwellOverlay(
    currentImage: ScreenshotItem,
    isFullScreen: Boolean,
    isTransformed: Boolean,
    isOverlayOpen: Boolean,
    onLoadLowConfidenceFace: suspend (Long) -> LowConfidenceFaceNudge?,
    onDismissNudge: (Long) -> Unit,
    onFixClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val context = LocalContext.current
    val redColor = if (colors.isDark) Color(0xFFEF4444) else Color(0xFFDC2626)
    val accentColor = if (colors.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)

    var visibleNudge by remember { mutableStateOf<LowConfidenceFaceNudge?>(null) }
    var croppedFaceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val sessionDismissedIds = remember { mutableStateMapOf<Long, Boolean>() }

    DisposableEffect(croppedFaceBitmap) {
        val held = croppedFaceBitmap
        onDispose {
            if (held != null && !held.isRecycled) held.recycle()
        }
    }

    LaunchedEffect(
        currentImage.id,
        currentImage.isVideo,
        isFullScreen,
        isTransformed,
        isOverlayOpen
    ) {
        visibleNudge = null
        croppedFaceBitmap = null

        if (currentImage.isVideo || isFullScreen || isTransformed || isOverlayOpen) {
            return@LaunchedEffect
        }
        if (sessionDismissedIds[currentImage.id] == true) {
            return@LaunchedEffect
        }

        val candidate = onLoadLowConfidenceFace(currentImage.id)
        if (!LowConfidenceDwellLogic.shouldTriggerLowConfidenceDwell(
                nudge = candidate,
                isVideo = currentImage.isVideo,
                isFullScreen = isFullScreen,
                isTransformed = isTransformed,
                isOverlayOpen = isOverlayOpen
            )
        ) {
            return@LaunchedEffect
        }

        val confirmedNudge = candidate ?: return@LaunchedEffect
        delay(LowConfidenceDwellLogic.DWELL_DELAY_MS)

        // Extract crisp thumbnail crop on IO right before showing
        val crop = withContext(Dispatchers.IO) {
            decodeSampledFaceCrop(context, currentImage.uri, confirmedNudge.faceBounds)
        }
        croppedFaceBitmap = crop
        visibleNudge = confirmedNudge
    }

    AnimatedVisibility(
        visible = visibleNudge != null,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier
    ) {
        val nudge = visibleNudge ?: return@AnimatedVisibility
        val pillBg = if (colors.isDark) Color(0xE6141418) else Color(0xF2FFFFFF)
        val pillBorder = if (colors.isDark) Color(0x33FFFFFF) else Color(0x22000000)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = RoundedCornerShape(24.dp),
                    ambientColor = Color.Black.copy(alpha = 0.25f),
                    spotColor = Color.Black.copy(alpha = 0.25f)
                )
                .clip(RoundedCornerShape(24.dp))
                .background(pillBg)
                .border(1.dp, pillBorder, RoundedCornerShape(24.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Leading: 36.dp Circular Face Crop with Red ring
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated)
                    .border(1.8.dp, redColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                val bmp = croppedFaceBitmap
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Low-confidence face",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                    )
                } else {
                    PickerPersonAvatar(nudge.avatarPath, 36)
                }
            }

            // Center: Primary & Red-highlighted secondary line
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = "Not sure about this face",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildAnnotatedString {
                        append("Low confidence ")
                        withStyle(
                            SpanStyle(
                                color = redColor,
                                fontWeight = FontWeight.Bold
                            )
                        ) {
                            append("(${nudge.confidencePercent}%)")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = colors.textSecondary,
                        fontSize = 11.5.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Trailing: Fix Pill Button + Dismiss (X)
            Button(
                onClick = {
                    visibleNudge = null
                    onFixClick(nudge.imageId)
                },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = if (colors.isDark) Color.Black else Color.White
                )
            ) {
                Text(
                    text = "Fix",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceElevated)
                    .border(0.75.dp, colors.border, CircleShape)
                    .clickable {
                        sessionDismissedIds[nudge.imageId] = true
                        visibleNudge = null
                        onDismissNudge(nudge.imageId)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss nudge",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

private fun decodeSampledFaceCrop(
    context: Context,
    uri: Uri,
    boundsJson: String
): Bitmap? {
    val nb = NormalizedFaceBounds.parseJson(boundsJson) ?: return null
    return runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) return null

        var sample = 1
        while (max(origW / sample, origH / sample) > 720) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        try {
            val w = decoded.width
            val h = decoded.height
            val cx = ((nb.left + nb.right) * 0.5f * w)
            val cy = ((nb.top + nb.bottom) * 0.5f * h)
            val boxW = (nb.right - nb.left) * w
            val boxH = (nb.bottom - nb.top) * h
            val side = (max(boxW, boxH) * 1.35f).roundToInt().coerceAtLeast(16)
            val left = (cx - side * 0.5f).roundToInt().coerceIn(0, (w - 1).coerceAtLeast(0))
            val top = (cy - side * 0.5f).roundToInt().coerceIn(0, (h - 1).coerceAtLeast(0))
            val cropW = side.coerceAtMost(w - left).coerceAtLeast(1)
            val cropH = side.coerceAtMost(h - top).coerceAtLeast(1)
            Bitmap.createBitmap(decoded, left, top, cropW, cropH)
        } finally {
            if (!decoded.isRecycled) decoded.recycle()
        }
    }.getOrNull()
}
