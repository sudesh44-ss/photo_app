package com.example.photo.ui.screens.player

import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.engine.player.CompressedVideoResult
import com.example.photo.engine.player.TargetSizeVideoCompressor
import com.example.photo.engine.player.TargetVideoSizePreset
import kotlinx.coroutines.launch

/**
 * Target-Size Smart Video Compressor Dialog (`15 MB`, `25 MB`, `50 MB`, or `Custom MB`)
 * backed by `TargetSizeVideoCompressor` (`Media3 Transformer` H.265 / H.264).
 */
@Composable
fun VideoCompressorDialog(
    sourceUri: Uri,
    baseTitle: String,
    durationMs: Long,
    sourceWidth: Int,
    sourceHeight: Int,
    saveToMovies: Boolean = true,
    onDismiss: () -> Unit,
    onCompressed: (CompressedVideoResult) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedPresetMb by remember { mutableIntStateOf(TargetVideoSizePreset.MB_25.targetMb) }
    var useCustom by remember { mutableStateOf(false) }
    var customMbInput by remember { mutableStateOf("35") }
    var isCompressing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    val activeTargetMb = if (useCustom) {
        customMbInput.toIntOrNull()?.coerceIn(2, 2000) ?: 25
    } else {
        selectedPresetMb
    }
    val previewPlan = remember(activeTargetMb, durationMs, sourceWidth, sourceHeight) {
        TargetSizeVideoCompressor.computeCompressionPlan(
            targetMb = activeTargetMb,
            durationMs = durationMs.coerceAtLeast(2_000L),
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight
        )
    }

    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = { if (!isCompressing) onDismiss() },
        containerColor = Color(0xF511131A),
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF38BDF8).copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Compress,
                        contentDescription = null,
                        tint = Color(0xFF7DD3FC),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = "Compress Video to Size",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    Text(
                        text = "Smart H.265/H.264 target-bitrate encoder",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TargetVideoSizePreset.entries.forEach { preset ->
                        val selected = !useCustom && selectedPresetMb == preset.targetMb
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) Color(0xFF38BDF8).copy(alpha = 0.24f)
                                    else Color.White.copy(alpha = 0.08f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (selected) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable(enabled = !isCompressing) {
                                    useCustom = false
                                    selectedPresetMb = preset.targetMb
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = preset.label,
                                color = if (selected) Color(0xFFBAE6FD) else Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (useCustom) Color(0xFF38BDF8).copy(alpha = 0.24f)
                                else Color.White.copy(alpha = 0.08f)
                            )
                            .border(
                                width = 1.dp,
                                color = if (useCustom) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable(enabled = !isCompressing) { useCustom = true }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Custom",
                            color = if (useCustom) Color(0xFFBAE6FD) else Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp
                        )
                    }
                }

                if (useCustom) {
                    OutlinedTextField(
                        value = customMbInput,
                        onValueChange = { raw ->
                            customMbInput = raw.filter { it.isDigit() }.take(4)
                        },
                        enabled = !isCompressing,
                        label = { Text("Target Size (MB)", color = Color.White.copy(alpha = 0.7f)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF38BDF8),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Target: $activeTargetMb MB • Scale: ${previewPlan.targetShortEdgePx}p",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        )
                        Text(
                            text = "Video ${(previewPlan.targetVideoBitrateBps / 1000)} kbps + AAC ${(previewPlan.audioBitrateBps / 1000)} kbps",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 11.5.sp
                            )
                        )
                    }
                }

                if (isCompressing) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = Color(0xFF38BDF8),
                            trackColor = Color.White.copy(alpha = 0.14f)
                        )
                        Text(
                            text = "Compressing (${(progress * 100).toInt()}%)...",
                            style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFBAE6FD))
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isCompressing,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                onClick = {
                    isCompressing = true
                    progress = 0f
                    scope.launch {
                        val result = TargetSizeVideoCompressor.compressVideoToTargetMb(
                            context = context,
                            sourceUri = sourceUri,
                            baseTitle = baseTitle,
                            targetMb = activeTargetMb,
                            durationMs = durationMs.coerceAtLeast(2_000L),
                            sourceWidth = sourceWidth,
                            sourceHeight = sourceHeight,
                            preferHevc = true,
                            saveToMovies = saveToMovies,
                            onProgress = { p -> progress = p }
                        )
                        isCompressing = false
                        if (result != null) {
                            onCompressed(result)
                        } else {
                            Toast.makeText(context, "Unable to compress this video", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            ) {
                Text(if (isCompressing) "Working..." else "Compress", color = Color.White)
            }
        },
        dismissButton = {
            if (!isCompressing) {
                com.example.photo.ui.components.GlimpseSecondaryDialogButton(
                    text = "Cancel",
                    onClick = onDismiss
                )
            }
        }
    )
}
