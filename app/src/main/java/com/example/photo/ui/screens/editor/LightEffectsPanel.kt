package com.example.photo.ui.screens.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.editor.LightEffectPreset
import com.example.photo.engine.editor.LightEffectsEngine
import com.example.photo.ui.theme.LocalAppColors
import kotlin.math.roundToInt

/**
 * Atmospheric `Light effects` Suite (`100531.jpg`–`100535.jpg`):
 * - Intensity slider (`0%..100%`)
 * - Horizontal `64.dp × 64.dp` rounded live preview cards for all 12 `LightEffectPreset`s
 * - Bottom `✕` / `Light effects` / `✓` bar
 */
@Composable
fun LightEffectsPanel(
    selectedPreset: LightEffectPreset,
    intensity: Float,
    previewThumb: Bitmap?,
    onSelectPreset: (LightEffectPreset) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onCancel: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val accentBlue = if (colors.isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (selectedPreset != LightEffectPreset.NONE) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.WbSunny,
                    contentDescription = "Light effect intensity",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Slider(
                    value = intensity,
                    onValueChange = onIntensityChange,
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = accentBlue,
                        activeTrackColor = accentBlue,
                        inactiveTrackColor = colors.border
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${intensity.roundToInt()}%",
                    color = accentBlue,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(LightEffectPreset.entries, key = { it.name }) { preset ->
                val sel = preset == selectedPreset
                val renderedTile = remember(previewThumb, preset) {
                    if (previewThumb != null && !previewThumb.isRecycled) {
                        LightEffectsEngine.renderPreviewThumbnail(previewThumb, preset)
                    } else null
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.clickable { onSelectPreset(preset) }
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (sel) 2.dp else 1.dp,
                                color = if (sel) accentBlue else colors.border,
                                shape = RoundedCornerShape(14.dp)
                            )
                            .background(colors.cardFill),
                        contentAlignment = Alignment.Center
                    ) {
                        if (renderedTile != null && !renderedTile.isRecycled) {
                            Image(
                                bitmap = renderedTile.asImageBitmap(),
                                contentDescription = preset.label,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(accentBlue.copy(alpha = 0.2f))
                            )
                        }
                    }

                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (sel) accentBlue else colors.textSecondary
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Bottom `✕` / `Light effects` / `✓` row (`100531.jpg`–`100535.jpg`)
        Row(
            modifier = Modifier.fillMaxWidth(),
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
                Icon(Icons.Rounded.Close, contentDescription = "Cancel light effect", tint = colors.textPrimary, modifier = Modifier.size(18.dp))
            }

            Text(
                text = "Light effects",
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
                Icon(Icons.Rounded.Check, contentDescription = "Apply light effect", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}
