package com.example.photo.ui.screens.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.player.SubtitleCue

data class DualSubtitleLinePair(
    val primaryText: String?,
    val secondaryText: String?
)

object DualSubtitleLookup {
    fun findActivePair(
        primaryCues: List<SubtitleCue>,
        secondaryCues: List<SubtitleCue>,
        positionMs: Long,
        subtitleDelayMs: Long
    ): DualSubtitleLinePair {
        val shifted = positionMs - subtitleDelayMs
        val primaryCue = primaryCues.firstOrNull { shifted in it.startMs..it.endMs }
        val secondaryCue = secondaryCues.firstOrNull { shifted in it.startMs..it.endMs }
        val primary = primaryCue?.originalText?.trim()?.takeIf { it.isNotEmpty() }
        val secondary = when {
            secondaryCue != null -> secondaryCue.displayText(preferTranslated = true).trim().takeIf { it.isNotEmpty() }
            primaryCue != null && !primaryCue.translatedText.isNullOrBlank() -> primaryCue.translatedText.trim()
            else -> null
        }
        return DualSubtitleLinePair(
            primaryText = primary,
            secondaryText = if (secondary == primary) null else secondary
        )
    }
}

/**
 * Dual-Subtitle Learning Overlay displaying Primary original language subtitle cleanly above
 * Secondary translated subtitle line, shifting smoothly upward whenever player HUD controls
 * or skip pills are visible.
 */
@Composable
fun DualSubtitleOverlay(
    enabled: Boolean,
    positionMs: Long,
    subtitleDelayMs: Long,
    primaryCues: List<SubtitleCue>,
    secondaryCues: List<SubtitleCue>,
    controlsVisible: Boolean,
    isSkipPillVisible: Boolean,
    modifier: Modifier = Modifier
) {
    val pair = if (enabled && (primaryCues.isNotEmpty() || secondaryCues.isNotEmpty())) {
        DualSubtitleLookup.findActivePair(primaryCues, secondaryCues, positionMs, subtitleDelayMs)
    } else {
        DualSubtitleLinePair(null, null)
    }
    val activePrimary = pair.primaryText
    val activeSecondary = pair.secondaryText

    val bottomClearance by animateDpAsState(
        targetValue = when {
            controlsVisible -> 132.dp
            isSkipPillVisible -> 64.dp
            else -> 24.dp
        },
        label = "dual_sub_clearance"
    )

    AnimatedVisibility(
        visible = enabled && (!activePrimary.isNullOrBlank() || !activeSecondary.isNullOrBlank()),
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = bottomClearance)
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xC9080A0F))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (!activePrimary.isNullOrBlank()) {
                    Text(
                        text = activePrimary,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                    )
                }
                if (!activeSecondary.isNullOrBlank()) {
                    Text(
                        text = activeSecondary,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color(0xFF93C5FD),
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.5.sp,
                            textAlign = TextAlign.Center
                        )
                    )
                }
            }
        }
    }
}
