package com.example.photo.ui.screens.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.BlurCircular
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.FaceRetouchingNatural
import androidx.compose.material.icons.outlined.FilterCenterFocus
import androidx.compose.material.icons.outlined.Healing
import androidx.compose.material.icons.outlined.Height
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Mood
import androidx.compose.material.icons.outlined.North
import androidx.compose.material.icons.outlined.OpenWith
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.editor.BeautyParams
import com.example.photo.engine.editor.BeautyTool
import com.example.photo.ui.theme.LocalAppColors
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 19-Control Facial Retouching Suite Panel (`100521.jpg`–`100523.jpg`):
 * - Floating top-right Before / After press-and-hold `Compare` icon
 * - Precision slider (`0..100` or `-50..+50`) above icon strip
 * - Horizontally scrollable 19-tool strip (`Auto` with active red indicator dot + 18 skin/face tools)
 * - Bottom `✕` (Cancel restoring snapshot) / `Beauty` / `✓` (Apply) row
 */
@Composable
fun BeautyEditorPanel(
    beautyParams: BeautyParams,
    onParamsChange: (BeautyParams) -> Unit,
    onCompareHoldChange: (Boolean) -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val accentBlue = if (colors.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
    var selectedTool by remember { mutableStateOf(BeautyTool.AUTO) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Row A: Active Slider OR Compare Before/After Hold Button (100521.jpg)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (selectedTool != BeautyTool.AUTO) {
                val curVal = beautyParams[selectedTool]
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedTool.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = "${curVal.roundToInt()}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = accentBlue,
                                fontWeight = FontWeight.Bold
                            )
                        )
                    }
                    Slider(
                        value = curVal,
                        onValueChange = { onParamsChange(beautyParams.withValue(selectedTool, it)) },
                        valueRange = selectedTool.sliderRange,
                        colors = SliderDefaults.colors(
                            thumbColor = accentBlue,
                            activeTrackColor = accentBlue,
                            inactiveTrackColor = colors.border
                        )
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
            } else {
                Text(
                    text = if (beautyParams.autoEnabled) "Natural Auto Beauty active" else "Tap Auto or choose a retouch tool",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (beautyParams.autoEnabled) accentBlue else colors.textSecondary,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            // Floating Press-and-Hold Compare (`Before / After`) Icon Button (`100521.jpg`)
            Surface(
                shape = CircleShape,
                color = colors.cardFill,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .size(40.dp)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            onCompareHoldChange(true)
                            try {
                                waitForUpOrCancellation()
                            } finally {
                                onCompareHoldChange(false)
                            }
                        }
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Compare,
                        contentDescription = "Hold to compare original",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }

        // Row B: 19-Control Scrollable Facial Retouching Strip (100521.jpg–100523.jpg)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            items(BeautyTool.entries, key = { it.name }) { tool ->
                val isSelected = tool == selectedTool
                val hasValue = if (tool == BeautyTool.AUTO) beautyParams.autoEnabled else abs(beautyParams[tool]) >= 0.5f
                val icon = beautyIconForTool(tool)

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier
                        .width(66.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            selectedTool = tool
                            if (tool == BeautyTool.AUTO) {
                                onParamsChange(beautyParams.toggleAuto())
                            }
                        }
                        .padding(vertical = 3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(
                                when {
                                    isSelected -> accentBlue.copy(alpha = 0.16f)
                                    hasValue -> colors.surfaceElevated
                                    else -> colors.cardFill
                                }
                            )
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) accentBlue else colors.border,
                                shape = RoundedCornerShape(15.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = tool.label,
                            tint = if (isSelected || hasValue) accentBlue else colors.textPrimary,
                            modifier = Modifier.size(21.dp)
                        )
                        // Red active indicator dot on Auto (and modified tools) — 100521.jpg
                        if ((tool == BeautyTool.AUTO && beautyParams.autoEnabled) || (tool != BeautyTool.AUTO && hasValue)) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (tool == BeautyTool.AUTO) Color(0xFFEF4444) else accentBlue)
                            )
                        }
                    }

                    Text(
                        text = tool.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (isSelected) accentBlue else colors.textSecondary,
                            fontSize = 10.5.sp,
                            fontWeight = if (isSelected || hasValue) FontWeight.SemiBold else FontWeight.Normal,
                            lineHeight = 12.sp
                        ),
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Row C: Cancel (✕) / Title ("Beauty") / Confirm (✓)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onCancel,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.cardFill)
                    .border(1.dp, colors.border, CircleShape)
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Cancel beauty edits", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            }

            Text(
                text = "Beauty",
                style = MaterialTheme.typography.titleSmall.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
            )

            IconButton(
                onClick = onApply,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(accentBlue)
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "Apply beauty edits", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun beautyIconForTool(tool: BeautyTool): ImageVector = when (tool) {
    BeautyTool.AUTO -> Icons.Outlined.AutoAwesome
    BeautyTool.SMOOTH -> Icons.Outlined.BlurCircular
    BeautyTool.WHITENING -> Icons.Outlined.LightMode
    BeautyTool.SKIN_TONE -> Icons.Outlined.Palette
    BeautyTool.TRIM -> Icons.Outlined.ContentCut
    BeautyTool.SLIMMING -> Icons.Outlined.FaceRetouchingNatural
    BeautyTool.FACE_RESHAPING -> Icons.Outlined.Face
    BeautyTool.SHORT_FACE -> Icons.Outlined.Compress
    BeautyTool.CHIN -> Icons.Outlined.Height
    BeautyTool.ACNE -> Icons.Outlined.Healing
    BeautyTool.BIG_EYES -> Icons.Outlined.Visibility
    BeautyTool.EYE_SPAN -> Icons.Outlined.OpenWith
    BeautyTool.BRIGHT_EYES -> Icons.Outlined.AutoFixHigh
    BeautyTool.DARK_CIRCLES -> Icons.Outlined.Bedtime
    BeautyTool.FOREHEAD -> Icons.Outlined.Tune
    BeautyTool.NOSE_RESHAPING -> Icons.Outlined.FilterCenterFocus
    BeautyTool.THIN_NOSE -> Icons.Outlined.Compress
    BeautyTool.LIFT_NOSE -> Icons.Outlined.North
    BeautyTool.MOUTH -> Icons.Outlined.Mood
}
