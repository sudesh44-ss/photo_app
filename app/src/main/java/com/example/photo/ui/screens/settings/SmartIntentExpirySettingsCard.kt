package com.example.photo.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.intelligence.EphemeralCategory
import com.example.photo.engine.intelligence.EphemeralExpiryAction
import com.example.photo.engine.intelligence.EphemeralExpiryWindow
import com.example.photo.ui.components.GlassToggle
import com.example.photo.ui.theme.LocalAppColors

/**
 * Shared Frosted Liquid Glass Settings Card for Context-Aware Ephemeral Self-Destruct (`Smart Intent Expiry`).
 * Shown in both Privacy & Security and Storage & Cleanup.
 */
@Composable
fun SmartIntentExpirySettingsCard(
    enabled: Boolean,
    windowHours: Int,
    actionId: String,
    enabledCategories: Set<String>,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectWindowHours: (Int) -> Unit,
    onSelectAction: (String) -> Unit,
    onToggleCategory: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalAppColors.current
    val shape = RoundedCornerShape(18.dp)
    val accent = Color(0xFFF59E0B)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (!colors.isDark) Color(0xFFF8F9FA) else Color(0x14FFFFFF))
            .border(1.dp, if (!colors.isDark) Color(0x14000000) else Color(0x26FFFFFF), shape)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleEnabled(!enabled) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (enabled) accent.copy(alpha = 0.18f) else colors.cardFill)
                    .border(
                        1.dp,
                        if (enabled) accent.copy(alpha = 0.45f) else colors.border,
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoDelete,
                    contentDescription = null,
                    tint = if (enabled) accent else colors.textPrimary,
                    modifier = Modifier.size(21.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Smart Intent Expiry",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp
                    )
                )
                Text(
                    text = "Auto-expire temporary OTPs, Wi-Fi/QR passes, tickets & order receipts",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = colors.textSecondary,
                        fontSize = 12.sp
                    )
                )
            }
            GlassToggle(checked = enabled, onCheckedChange = onToggleEnabled)
        }

        AnimatedVisibility(visible = enabled) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Expiry Window",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = colors.textSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val activeWindow = EphemeralExpiryWindow.fromHours(windowHours)
                        EphemeralExpiryWindow.entries.forEach { win ->
                            val selected = win == activeWindow
                            ExpiryOptionChip(
                                label = win.label,
                                selected = selected,
                                accent = accent,
                                onClick = { onSelectWindowHours(win.hours) }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Expiry Action",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = colors.textSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val activeAction = EphemeralExpiryAction.fromId(actionId)
                        EphemeralExpiryAction.entries.forEach { act ->
                            ExpiryOptionChip(
                                label = act.label,
                                selected = act == activeAction,
                                accent = accent,
                                onClick = { onSelectAction(act.id) }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Categories to Auto-Expire",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = colors.textSecondary,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    EphemeralCategory.entries.forEach { cat ->
                        val catChecked = cat.id in enabledCategories
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (colors.isDark) Color(0x0EFFFFFF) else Color(0xFFEFF1F5))
                                .clickable { onToggleCategory(cat.id, !catChecked) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (catChecked) accent else Color.Transparent)
                                    .border(
                                        1.5.dp,
                                        if (catChecked) accent else colors.border,
                                        RoundedCornerShape(6.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (catChecked) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.Black,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Text(
                                text = cat.shortLabel,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 13.sp
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpiryOptionChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    val colors = LocalAppColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(
                when {
                    selected && colors.isDark -> accent.copy(alpha = 0.22f)
                    selected -> accent.copy(alpha = 0.16f)
                    colors.isDark -> Color(0x14FFFFFF)
                    else -> Color(0xFFEAECEF)
                }
            )
            .border(
                1.dp,
                if (selected) accent.copy(alpha = 0.65f) else colors.borderSubtle,
                CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                color = if (selected) (if (colors.isDark) Color(0xFFFCD34D) else Color(0xFFB45309)) else colors.textPrimary,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            )
        )
    }
}
