package com.example.photo.ui.screens.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.photo.engine.editor.PhotoUnblurUpscaler
import com.example.photo.engine.editor.UnblurRestoreResult
import com.example.photo.engine.editor.UnblurScaleFactor
import com.example.photo.engine.viewer.DocumentScannerProcessor
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Interactive AI Unblur & `2x / 4x` Face & Detail Restoration Modal
 * with real-time Before / After draggable split-slider preview and save to `Pictures/Glimpse`.
 */
@Composable
fun UnblurRestoreModal(
    item: ScreenshotItem,
    initialScale: UnblurScaleFactor = UnblurScaleFactor.SCALE_2X,
    onSavedCopy: (displayName: String) -> Unit,
    onError: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var selectedScale by remember { mutableStateOf(initialScale) }
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    var result by remember(item.id, selectedScale) { mutableStateOf<UnblurRestoreResult?>(null) }
    var isProcessing by remember(item.id, selectedScale) { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(item.id, selectedScale) {
        isProcessing = true
        val src = DocumentScannerProcessor.loadSourceBitmap(context, item, maxDim = 1440)
        if (src == null) {
            isProcessing = false
            onError("Unable to decode image for HD restoration")
            onDismiss()
            return@LaunchedEffect
        }
        result = PhotoUnblurUpscaler.restoreAndUpscale(context, src, selectedScale)
        if (!src.isRecycled) src.recycle()
        isProcessing = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF06070A))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    Column {
                        Text(
                            text = "AI Unblur & HD Restore",
                            style = MaterialTheme.typography.titleMedium.copy(color = Color.White, fontWeight = FontWeight.Bold)
                        )
                        val infoText = result?.let {
                            "${it.restoredBitmap.width}×${it.restoredBitmap.height}" +
                                if (it.faceCountEnhanced > 0) " • ${it.faceCountEnhanced} face(s) sharpened" else ""
                        } ?: "Enhancing sharpness & micro-detail..."
                        Text(
                            text = infoText,
                            style = MaterialTheme.typography.bodySmall.copy(color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp)
                        )
                    }
                }
            }

            // Before / After Draggable Split-Slider Stage
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF0E1016))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            splitFraction = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0.05f, 0.95f)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val widthPx = with(density) { maxWidth.toPx() }
                val activeResult = result
                if (activeResult != null) {
                    // Restored Layer (Full background -> visible right of divider)
                    Image(
                        bitmap = activeResult.restoredBitmap.asImageBitmap(),
                        contentDescription = "Restored HD",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Original Before Layer clipped left of splitFraction
                    Image(
                        bitmap = activeResult.beforePreview.asImageBitmap(),
                        contentDescription = "Original",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                clipRect(right = size.width * splitFraction) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                    )

                    // Split line & circular drag knob
                    val lineOffsetPx = (widthPx * splitFraction).roundToInt()
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset { IntOffset(lineOffsetPx - 1, 0) }
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(Color.White.copy(alpha = 0.92f))
                    )
                    val knobHalfPx = with(density) { 18.dp.toPx() }.roundToInt()
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset { IntOffset(lineOffsetPx - knobHalfPx, 0) }
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(0xE8101218))
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.CompareArrows,
                            contentDescription = "Split slider",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    // Before / After corner pills
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Before", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(CircleShape)
                            .background(Color(0xE616A34A))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "After (${selectedScale.label})",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (isProcessing || isSaving) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(18.dp)
                    ) {
                        CircularProgressIndicator(color = Color(0xFF38BDF8), strokeWidth = 2.5.dp)
                    }
                }
            }

            // 1x / 2x HD / 4x Ultra Factor Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UnblurScaleFactor.entries.forEach { factor ->
                    val selected = factor == selectedScale
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color.White.copy(alpha = 0.10f))
                            .border(1.dp, if (selected) Color.White else Color.White.copy(alpha = 0.16f), CircleShape)
                            .clickable(enabled = !isProcessing && !isSaving) { selectedScale = factor }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selected) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = Color.Black, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = factor.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (selected) Color.Black else Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
            }

            // Save Restored Copy CTA
            Button(
                enabled = result != null && !isProcessing && !isSaving,
                onClick = {
                    val active = result ?: return@Button
                    isSaving = true
                    scope.launch {
                        val exported = DocumentScannerProcessor.exportEnhancedImage(
                            context = context,
                            scannedBitmap = active.restoredBitmap,
                            baseTitle = "${item.filename.substringBeforeLast('.')}_${selectedScale.name.lowercase()}"
                        )
                        isSaving = false
                        if (exported != null) {
                            onSavedCopy(exported.displayName)
                        } else {
                            onError("Failed to save restored HD copy")
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF38BDF8), contentColor = Color.Black)
            ) {
                Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save Restored ${selectedScale.label} Copy", fontWeight = FontWeight.Bold)
            }
        }
    }
}
