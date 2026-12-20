package com.example.photo.ui.screens.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.HourglassTop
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
import com.example.photo.engine.intelligence.EphemeralIntentDetector
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.components.GlassToggle
import com.example.photo.ui.theme.LocalAppColors

/**
 * Floating Frosted Liquid Glass countdown badge (`⏳ Auto-Deletes in ... • Keep`) shown above
 * the viewer bottom dock whenever `autoExpireEnabled == true`.
 */
@Composable
fun EphemeralCountdownPill(
    item: ScreenshotItem,
    expiryActionId: String,
    onKeepPermanently: () -> Unit,
    modifier: Modifier = Modifier
) {
    val expiresAt = item.expiresAtTimestampMs ?: return
    if (!item.autoExpireEnabled) return

    val colors = LocalAppColors.current
    val remaining = EphemeralIntentDetector.formatRemainingTime(expiresAt)
    val verb = EphemeralExpiryAction.fromId(expiryActionId).pillVerb
    val pillBg = if (colors.isDark) Color(0xE0111218) else Color(0xEBF7F8FC)
    val textPrimary = if (colors.isDark) Color.White else Color(0xFF111827)
    val accentAmber = if (colors.isDark) Color(0xFFFBBF24) else Color(0xFFD97706)
    val keepBg = if (colors.isDark) Color(0xFF22C55E).copy(alpha = 0.22f) else Color(0xFF16A34A).copy(alpha = 0.14f)
    val keepText = if (colors.isDark) Color(0xFF86EFAC) else Color(0xFF15803D)

    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(pillBg)
            .border(1.dp, accentAmber.copy(alpha = 0.50f), CircleShape)
            .padding(start = 11.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.HourglassTop,
            contentDescription = null,
            tint = accentAmber,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = "$verb in $remaining",
            style = MaterialTheme.typography.labelMedium.copy(
                color = textPrimary,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
        )
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(keepBg)
                .border(1.dp, keepText.copy(alpha = 0.45f), CircleShape)
                .clickable(onClick = onKeepPermanently)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = "Keep",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = keepText,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp
                )
            )
        }
    }
}

/**
 * Per-photo `Auto-Expire (Self-Destruct)` toggle row embedded inside the Viewer's `About / Info` sheet.
 */
@Composable
fun AutoExpireAboutToggleRow(
    item: ScreenshotItem,
    onToggleAutoExpire: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = Color(0xFFF59E0B)
    val detectedLabel = EphemeralCategory.fromId(item.ephemeralCategory)?.label
    val statusSubtext = when {
        item.autoExpireEnabled && item.expiresAtTimestampMs != null ->
            "Expires in ${EphemeralIntentDetector.formatRemainingTime(item.expiresAtTimestampMs)}"
        detectedLabel != null -> "Detected: $detectedLabel"
        else -> "Automatically clean up after expiry window"
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF18191E))
            .border(
                1.dp,
                if (item.autoExpireEnabled) accent.copy(alpha = 0.45f) else Color(0x24FFFFFF),
                RoundedCornerShape(14.dp)
            )
            .clickable { onToggleAutoExpire(!item.autoExpireEnabled) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoDelete,
            contentDescription = null,
            tint = if (item.autoExpireEnabled) accent else Color(0xFFA1A1AA),
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Auto-Expire (Self-Destruct)",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = statusSubtext,
                color = if (item.autoExpireEnabled) Color(0xFFFCD34D) else Color(0xFFA1A1AA),
                fontSize = 11.5.sp
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        GlassToggle(
            checked = item.autoExpireEnabled,
            onCheckedChange = onToggleAutoExpire
        )
    }
}
