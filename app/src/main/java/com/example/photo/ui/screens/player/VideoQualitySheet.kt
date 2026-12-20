package com.example.photo.ui.screens.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.player.QualityDeliveryMode
import com.example.photo.engine.player.WatchQualityChoice
import com.example.photo.engine.player.WatchQualityEntry
import com.example.photo.ui.components.GlimpseGlassTokens
import com.example.photo.ui.theme.LocalAppColors
import kotlin.math.roundToInt

/**
 * YouTube-style Frosted Liquid Glass Quality Selector Bottom Sheet (`v8.48.0`).
 * Displays Auto, Original, and non-upscaled resolution tiers, clearly labeling
 * Native Multi-Rendition Streams vs Cached / On-Demand Media3 Transformer HW Proxies.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoQualitySheet(
    entries: List<WatchQualityEntry>,
    selectedChoice: WatchQualityChoice,
    isAdaptiveStream: Boolean,
    sourceResolutionLabel: String,
    transcodeProgress: Float?,
    transcodeTargetLabel: String?,
    transcodeError: String?,
    onSelectChoice: (WatchQualityChoice) -> Unit,
    onCancelTranscode: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalAppColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GlimpseGlassTokens.sheetContainerColor(colors.isDark),
        contentColor = colors.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.HighQuality,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Video Quality",
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = if (isAdaptiveStream) {
                                "Adaptive multi-track stream ($sourceResolutionLabel)"
                            } else {
                                "Local source $sourceResolutionLabel • Instant HW Proxy available"
                            },
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = colors.textSecondary,
                                fontSize = 11.5.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (transcodeProgress != null) {
                val pct = (transcodeProgress * 100f).roundToInt().coerceIn(0, 100)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0x2238BDF8),
                    border = BorderStroke(1.dp, Color(0x6638BDF8)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Speed,
                                    contentDescription = null,
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Building smooth ${transcodeTargetLabel ?: "HD"} copy… $pct%",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                            IconButton(
                                onClick = onCancelTranscode,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Cancel proxy optimization",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        LinearProgressIndicator(
                            progress = { transcodeProgress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = Color(0xFF38BDF8),
                            trackColor = colors.border.copy(alpha = 0.45f)
                        )
                    }
                }
            }

            if (!transcodeError.isNullOrBlank()) {
                Text(
                    text = transcodeError,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = Color(0xFFF87171),
                        fontSize = 11.5.sp
                    )
                )
            }

            entries.forEach { entry ->
                val isSelected = entry.choice == selectedChoice
                val badgeAccent = when (entry.deliveryMode) {
                    QualityDeliveryMode.NATIVE_STREAM -> Color(0xFF38BDF8)
                    QualityDeliveryMode.CACHED_PROXY -> Color(0xFF34D399)
                    QualityDeliveryMode.ON_DEMAND_PROXY -> Color(0xFFFBBF24)
                    QualityDeliveryMode.SOURCE_FILE -> Color(0xFFA78BFA)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isSelected) badgeAccent.copy(alpha = 0.14f) else colors.cardFill
                        )
                        .border(
                            width = 1.dp,
                            color = if (isSelected) badgeAccent.copy(alpha = 0.72f) else colors.border,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable {
                            onSelectChoice(entry.choice)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (entry.choice == WatchQualityChoice.AUTO) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = if (isSelected) badgeAccent else colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.choice.label,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = colors.textPrimary,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = entry.choice.subtitle,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(badgeAccent.copy(alpha = 0.14f))
                                .border(1.dp, badgeAccent.copy(alpha = 0.45f), CircleShape)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = entry.badgeText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = badgeAccent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                        }

                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = "Selected",
                                tint = badgeAccent,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
