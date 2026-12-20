package com.example.photo.ui.screens.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.player.SleepTimerMode
import com.example.photo.engine.player.UniversalPlayerFactory
import kotlin.math.roundToInt

/**
 * AMOLED #0E0E12 Frosted Liquid Glass Sleep Timer Modal Sheet:
 * Off, 15/30/45/60 min, End of current video, and Custom (1-180 min).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SleepTimerSheet(
    currentMode: SleepTimerMode,
    remainingSeconds: Int,
    selectedPresetMinutes: Int,
    onSelectOff: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onSelectEndOfVideo: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    var customMinutes by remember {
        mutableIntStateOf(
            if (selectedPresetMinutes in 1..180) selectedPresetMinutes else 25
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = sheetShape,
        containerColor = Color.Transparent,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(sheetShape)
                .background(Color(0xF50B0B0E))
                .border(
                    1.dp,
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.05f))
                    ),
                    sheetShape
                )
                .imePadding()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.35f))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sleep Timer",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp
                    )
                )
                if (currentMode != SleepTimerMode.OFF) {
                    val statusLabel = when (currentMode) {
                        SleepTimerMode.MINUTES -> "Active • ${UniversalPlayerFactory.formatSleepCountdown(remainingSeconds)}"
                        SleepTimerMode.END_OF_VIDEO -> "Active • End of video"
                        SleepTimerMode.OFF -> ""
                    }
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = Color(0xFF38BDF8),
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PlayerGlassFilterChip(
                    label = "Off",
                    selected = currentMode == SleepTimerMode.OFF,
                    onClick = {
                        onSelectOff()
                        onDismiss()
                    }
                )
                listOf(15, 30, 45, 60).forEach { mins ->
                    PlayerGlassFilterChip(
                        label = "$mins min",
                        selected = currentMode == SleepTimerMode.MINUTES && selectedPresetMinutes == mins,
                        onClick = {
                            onSelectMinutes(mins)
                            onDismiss()
                        }
                    )
                }
                PlayerGlassFilterChip(
                    label = "End of video",
                    selected = currentMode == SleepTimerMode.END_OF_VIDEO,
                    onClick = {
                        onSelectEndOfVideo()
                        onDismiss()
                    }
                )
            }

            // Custom minutes (1-180 min)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0x0DFFFFFF))
                    .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Custom Duration",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    Text(
                        text = "$customMinutes min",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
                Slider(
                    value = customMinutes.toFloat(),
                    onValueChange = { customMinutes = UniversalPlayerFactory.clampSleepMinutes(it.roundToInt()) },
                    valueRange = UniversalPlayerFactory.SLEEP_MIN_MINUTES.toFloat()..UniversalPlayerFactory.SLEEP_MAX_MINUTES.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlayerGlassFilterChip(
                            label = "-5m",
                            selected = false,
                            onClick = { customMinutes = UniversalPlayerFactory.clampSleepMinutes(customMinutes - 5) }
                        )
                        PlayerGlassFilterChip(
                            label = "+5m",
                            selected = false,
                            onClick = { customMinutes = UniversalPlayerFactory.clampSleepMinutes(customMinutes + 5) }
                        )
                    }
                    PlayerGlassFilterChip(
                        label = "Start $customMinutes min",
                        selected = true,
                        onClick = {
                            onSelectMinutes(customMinutes)
                            onDismiss()
                        }
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
internal fun PlayerGlassFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) Color.White else Color(0xFF17171D))
            .border(
                1.dp,
                if (selected) Color.White else Color.White.copy(alpha = 0.2f),
                CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                color = if (selected) Color.Black else Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.5.sp
            )
        )
    }
}
