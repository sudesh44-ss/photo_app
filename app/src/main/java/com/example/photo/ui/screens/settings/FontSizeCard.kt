package com.example.photo.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.ui.theme.AppFontManager
import com.example.photo.ui.theme.LocalAppColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * `Settings -> Appearance -> Font Size` card matching the exact stepped-slider layout:
 * Header pills (`100% (Default)` + `Reset`), `A−` / ticked Slider / `A+`,
 * `LIVE PREVIEW` inner card, and helper caption.
 */
@Composable
fun FontSizeCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    remember(context) { AppFontManager.ensureInitialized(context); true }

    val selectedFont by AppFontManager.selectedFontFlow.collectAsState()
    val fontScale by AppFontManager.fontScaleFlow.collectAsState()
    val activeFamily = remember(context, selectedFont) {
        AppFontManager.resolveFontFamily(context, selectedFont)
    }

    val percent = (fontScale * 100f).roundToInt()
    val isDefault = abs(fontScale - AppFontManager.DEFAULT_FONT_SCALE) < 0.005f
    val statusText = if (isDefault) "100% (Default)" else "$percent%"

    val neutralPillBg = if (colors.isDark) Color(0xFF23252C) else Color(0xFFEEEFF3)
    val trackColor = if (colors.isDark) Color(0xFF343844) else Color(0xFFD9DCE3)
    val activeTrackColor = if (colors.isDark) Color.White else Color(0xFF1F232A)
    val thumbColor = if (colors.isDark) Color.White else Color(0xFF1F232A)
    val previewBg = if (colors.isDark) colors.surfaceElevated else Color.White

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colors.cardFill,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // A. Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(neutralPillBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FormatSize,
                            contentDescription = null,
                            tint = colors.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "Font Size",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(neutralPillBg)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = statusText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(neutralPillBg)
                            .clickable(enabled = !isDefault) {
                                AppFontManager.setFontScale(context, AppFontManager.DEFAULT_FONT_SCALE)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Reset",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDefault) colors.textSecondary.copy(alpha = 0.55f) else colors.textPrimary,
                            maxLines = 1
                        )
                    }
                }
            }

            // B. Control Row: A− | Ticked Slider | A+
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val canDecrease = fontScale > AppFontManager.MIN_FONT_SCALE + 0.005f
                val canIncrease = fontScale < AppFontManager.MAX_FONT_SCALE - 0.005f

                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 52.dp)
                        .height(40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(neutralPillBg)
                        .clickable(enabled = canDecrease) {
                            AppFontManager.setFontScale(context, fontScale - AppFontManager.FONT_SCALE_STEP)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "A−",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (canDecrease) colors.textPrimary else colors.textSecondary.copy(alpha = 0.45f)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val min = AppFontManager.MIN_FONT_SCALE
                    val max = AppFontManager.MAX_FONT_SCALE
                    val range = max - min
                    val fraction = ((fontScale - min) / range).coerceIn(0f, 1f)

                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(40.dp)
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    if (size.width > 0) {
                                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        AppFontManager.setFontScale(context, min + frac * range)
                                    }
                                }
                            }
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    if (size.width > 0) {
                                        val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                        AppFontManager.setFontScale(context, min + frac * range)
                                    }
                                }
                            }
                    ) {
                        val centerY = size.height * 0.5f
                        val trackH = 4.dp.toPx()
                        val padX = 6.dp.toPx()
                        val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
                        val thumbX = padX + fraction * usableW

                        // Base track
                        drawRoundRect(
                            color = trackColor,
                            topLeft = Offset(padX, centerY - trackH * 0.5f),
                            size = Size(usableW, trackH),
                            cornerRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f)
                        )
                        // Active track
                        drawRoundRect(
                            color = activeTrackColor,
                            topLeft = Offset(padX, centerY - trackH * 0.5f),
                            size = Size((thumbX - padX).coerceAtLeast(0f), trackH),
                            cornerRadius = CornerRadius(trackH * 0.5f, trackH * 0.5f)
                        )
                        // 10 crisp vertical ticks (85%, 90%, 95%, 100%, 105%, 110%, 115%, 120%, 125%, 130%)
                        val tickCount = 9
                        for (i in 0..tickCount) {
                            val tx = padX + (i.toFloat() / tickCount.toFloat()) * usableW
                            val isMajor = i == 0 || i == 3 || i == 5 || i == 7 || i == 9
                            val tickH = if (isMajor) 12.dp.toPx() else 7.dp.toPx()
                            drawLine(
                                color = if (tx <= thumbX) activeTrackColor else trackColor,
                                start = Offset(tx, centerY - tickH * 0.5f),
                                end = Offset(tx, centerY + tickH * 0.5f),
                                strokeWidth = if (isMajor) 2.dp.toPx() else 1.5.dp.toPx()
                            )
                        }
                        // Vertical rounded-pill thumb
                        val thumbW = 8.dp.toPx()
                        val thumbH = 22.dp.toPx()
                        drawRoundRect(
                            color = thumbColor,
                            topLeft = Offset(thumbX - thumbW * 0.5f, centerY - thumbH * 0.5f),
                            size = Size(thumbW, thumbH),
                            cornerRadius = CornerRadius(thumbW * 0.5f, thumbW * 0.5f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        listOf("85%", "100%", "110%", "120%", "130%").forEach { lbl ->
                            Text(
                                text = lbl,
                                fontSize = 10.sp,
                                color = colors.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 52.dp)
                        .height(40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(neutralPillBg)
                        .clickable(enabled = canIncrease) {
                            AppFontManager.setFontScale(context, fontScale + AppFontManager.FONT_SCALE_STEP)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "A+",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (canIncrease) colors.textPrimary else colors.textSecondary.copy(alpha = 0.45f)
                    )
                }
            }

            // C. LIVE PREVIEW Inner Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(previewBg)
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "LIVE PREVIEW",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = colors.textSecondary,
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Bug Report",
                    fontFamily = activeFamily,
                    fontSize = (20f * fontScale).sp,
                    lineHeight = (26f * fontScale).sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "28 items • Saved locally",
                    fontFamily = activeFamily,
                    fontSize = (12.5f * fontScale).sp,
                    lineHeight = (17f * fontScale).sp,
                    color = colors.textSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Android stopped Glimpse in the background to free RAM (1593MB RSS).",
                    fontFamily = activeFamily,
                    fontSize = (13.5f * fontScale).sp,
                    lineHeight = (19f * fontScale).sp,
                    color = colors.textPrimary
                )
            }

            // D. Footer Helper Caption
            Text(
                text = "Drag slider or tap A− / A+ to adjust typography scale across the app.",
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = colors.textSecondary
            )
        }
    }
}
