package com.example.photo.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.ui.theme.LocalAppColors

/**
 * Splits a status toast message into crisp primary title + muted subtitle/destination
 * without awkward truncation (`Saved akp_...pdf to Documents/Glimpse_Exports` ->
 * `Saved PDF` + `Documents/Glimpse_Exports/akp_...pdf`).
 */
fun parseGlassToastParts(message: String): Pair<String, String?> {
    val trimmed = message.trim()
    if (trimmed.isEmpty()) return "" to null

    val savedToMatch = Regex("^Saved\\s+(.+?)\\s+to\\s+(.+)$", RegexOption.IGNORE_CASE).matchEntire(trimmed)
    if (savedToMatch != null) {
        val file = savedToMatch.groupValues[1].trim()
        val folder = savedToMatch.groupValues[2].trim().trimEnd('/')
        val title = when {
            file.endsWith(".pdf", ignoreCase = true) -> "Saved PDF"
            file.endsWith(".pptx", ignoreCase = true) -> "Saved PPTX"
            file.contains("watermarked", ignoreCase = true) || file.contains("_WM_", ignoreCase = true) -> "Watermark Saved"
            else -> "Saved $file"
        }
        val subtitle = "$folder/$file"
        return title to subtitle
    }

    if (trimmed.startsWith("Watermarked copy saved to ", ignoreCase = true)) {
        val dest = trimmed.removePrefix("Watermarked copy saved to ").trim()
        return "Watermark Applied" to dest
    }
    if (trimmed.equals("Photo moved to Hidden Vault", ignoreCase = true) ||
        trimmed.equals("Photo moved to Hidden Photos", ignoreCase = true)
    ) {
        return "Moved to Hidden Vault" to "Secured out of public gallery"
    }
    if (trimmed.equals("Photo restored from Hidden Vault", ignoreCase = true) ||
        trimmed.equals("Photo restored from Hidden Photos", ignoreCase = true)
    ) {
        return "Restored from Vault" to "Returned to gallery"
    }
    if (trimmed.equals("Moved to Archive", ignoreCase = true)) {
        return "Moved to Archive" to "Hidden from main timeline"
    }
    if (trimmed.equals("Restored from Archive", ignoreCase = true)) {
        return "Restored from Archive" to "Returned to main timeline"
    }
    if (trimmed.equals("Tagged as Emergency ICE Card", ignoreCase = true)) {
        return "Emergency ICE Tagged" to "Accessible while Safe-View locked"
    }
    if (trimmed.equals("Removed from Emergency ICE", ignoreCase = true)) {
        return "Emergency ICE Removed" to "Card unmarked"
    }
    if (trimmed.startsWith("Renamed to ", ignoreCase = true)) {
        return "Renamed" to trimmed.removePrefix("Renamed to ").trim()
    }
    if (trimmed.contains(": ")) {
        val head = trimmed.substringBefore(": ").trim()
        val tail = trimmed.substringAfter(": ").trim()
        if (head.length <= 28 && tail.isNotBlank()) return head to tail
    }
    return trimmed to null
}

/**
 * Unified Glimpse Frosted Liquid Glass floating toast pill (`103427.jpg` & `103435.jpg`),
 * replacing stock dark-grey Material `Snackbar` rectangles app-wide cleanly without
 * covering bottom navigation or action bars.
 */
@Composable
fun GlimpseGlassToastHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark

    SnackbarHost(
        hostState = hostState,
        modifier = modifier
    ) { snackbarData: SnackbarData ->
        val rawMessage = snackbarData.visuals.message
        val actionLabel = snackbarData.visuals.actionLabel
        val (title, subtitle) = parseGlassToastParts(rawMessage)
        val isPositive = rawMessage.contains("saved", ignoreCase = true) ||
            rawMessage.contains("renamed", ignoreCase = true) ||
            rawMessage.contains("restored", ignoreCase = true) ||
            rawMessage.contains("moved", ignoreCase = true) ||
            rawMessage.contains("watermark", ignoreCase = true) ||
            rawMessage.contains("updated", ignoreCase = true) ||
            rawMessage.contains("applied", ignoreCase = true) ||
            rawMessage.contains("copied", ignoreCase = true) ||
            rawMessage.contains("enabled", ignoreCase = true) ||
            rawMessage.contains("cleaned", ignoreCase = true)

        val pillShape = RoundedCornerShape(24.dp)
        val containerFill = if (isDark) Color(0xE016161B) else Color(0xEBFFFFFF)
        val rimBrush = Brush.verticalGradient(
            if (isDark) listOf(Color(0x52FFFFFF), Color(0x18FFFFFF))
            else listOf(Color(0x38FFFFFF), Color(0x18000000))
        )
        val badgeFill = if (isPositive) Color(0x2822C55E) else Color(0x2438BDF8)
        val badgeTint = if (isPositive) Color(0xFF22C55E) else Color(0xFF38BDF8)

        AnimatedContent(
            targetState = snackbarData,
            transitionSpec = {
                (slideInVertically(
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy),
                    initialOffsetY = { it / 2 }
                ) + fadeIn()).togetherWith(
                    slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut()
                )
            },
            label = "glimpseGlassToast"
        ) { data ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .shadow(elevation = 14.dp, shape = pillShape, ambientColor = Color.Black, spotColor = Color.Black)
                    .clip(pillShape)
                    .background(containerFill)
                    .border(1.dp, rimBrush, pillShape)
                    .pointerInput(data) {
                        var dragAccum = 0f
                        detectVerticalDragGestures(
                            onDragEnd = { dragAccum = 0f },
                            onVerticalDrag = { _, dragAmount ->
                                dragAccum += dragAmount
                                if (dragAccum > 28f) {
                                    data.dismiss()
                                }
                            }
                        )
                    }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(badgeFill),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPositive) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                        contentDescription = null,
                        tint = badgeTint,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Text(
                        text = title,
                        color = colors.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            color = colors.textSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!actionLabel.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isDark) Color(0x2838BDF8) else Color(0x1E0284C7))
                            .border(
                                1.dp,
                                if (isDark) Color(0x667DD3FC) else Color(0x550284C7),
                                CircleShape
                            )
                            .clickable { data.performAction() }
                            .padding(horizontal = 13.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = actionLabel,
                            color = if (isDark) Color(0xFFBAE6FD) else Color(0xFF0369A1),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

/**
 * Compact Frosted Liquid Glass processing pill shown during off-main-thread
 * watermark rendering (`Applying Stamp...`) so the user never sees a silent UI delay (`103435.jpg`).
 */
@Composable
fun GlimpseProcessingStatusPill(
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val pillShape = CircleShape
    val surfaceColor = if (isDark) Color(0xE816161B) else Color(0xF2FFFFFF)
    val rimColor = if (isDark) Color(0x38FFFFFF) else Color(0x24000000)

    Row(
        modifier = modifier
            .shadow(12.dp, pillShape)
            .clip(pillShape)
            .background(surfaceColor)
            .border(1.dp, rimColor, pillShape)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = if (isDark) Color(0xFF7DD3FC) else Color(0xFF0284C7)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = label,
            color = colors.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}
