package com.example.photo.ui.screens.viewer

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.photo.data.MediaRepository
import com.example.photo.engine.viewer.DocumentAndSlidesExportEngine
import com.example.photo.engine.viewer.DocumentScannerProcessor
import com.example.photo.engine.viewer.SuperDocPreset
import com.example.photo.engine.viewer.ViewerExportResult
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * Interactive Frosted Liquid Glass `Super Document` Studio Sheet (`103430.jpg`):
 * - Displays step-by-step live feedback (`Detecting page & text` -> `Removing shadows` -> `Sharpening ink`).
 * - Renders an interactive draggable Before/After Split Comparison Slider (`Original` vs `Super Doc`).
 * - Offers `Auto Crisp Scan`, `Color Document`, and `High-Contrast B&W` presets + `Save Super Doc` / `Export PDF`.
 */
@Composable
fun SuperDocumentStudioSheet(
    item: ScreenshotItem,
    onSavedSuperDoc: (exportResult: ViewerExportResult, newMediaId: Long?) -> Unit,
    onExportPdfRequested: (enhancedBitmap: Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val isDark = colors.isDark
    val density = LocalDensity.current

    val sheetBg = if (isDark) Color(0xF511131A) else Color(0xF8F8FAFC)
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFFCBD5E1)
    val tileFill = if (isDark) Color.White.copy(alpha = 0.08f) else Color(0xFFE2E8F0)

    var selectedPreset by remember { mutableStateOf(SuperDocPreset.AUTO_CRISP_SCAN) }
    var sourcePreview by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var enhancedPreview by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var stepIndex by remember { mutableIntStateOf(0) }
    var isEnhancing by remember { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var splitFraction by remember { mutableFloatStateOf(0.55f) }

    LaunchedEffect(item.id, selectedPreset) {
        isEnhancing = true
        stepIndex = 0
        val src = sourcePreview ?: withContext(Dispatchers.IO) {
            DocumentScannerProcessor.loadSourceBitmap(context, item, maxDim = 1800)
        }
        sourcePreview = src
        if (src == null) {
            isEnhancing = false
            return@LaunchedEffect
        }
        stepIndex = 1
        val out = withContext(Dispatchers.Default) {
            DocumentAndSlidesExportEngine.applySuperDocumentEnhancement(src, selectedPreset)
        }
        stepIndex = 2
        val old = enhancedPreview
        enhancedPreview = out
        if (old != null && old !== out && old !== src && !old.isRecycled) {
            old.recycle()
        }
        isEnhancing = false
    }

    DisposableEffect(item.id) {
        onDispose {
            enhancedPreview?.takeIf { it !== sourcePreview && !it.isRecycled }?.recycle()
            sourcePreview?.takeIf { !it.isRecycled }?.recycle()
        }
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .padding(horizontal = 12.dp, vertical = 22.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.84f),
                shape = RoundedCornerShape(26.dp),
                color = sheetBg,
                border = BorderStroke(1.dp, cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header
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
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF38BDF8).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoFixHigh,
                                    contentDescription = null,
                                    tint = if (isDark) Color(0xFF7DD3FC) else Color(0xFF0284C7),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "Super Document Studio",
                                    color = colors.textPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = when {
                                        isEnhancing && stepIndex == 0 -> "1. Detecting page & text..."
                                        isEnhancing && stepIndex == 1 -> "2. Removing shadows & glare..."
                                        isEnhancing -> "3. Sharpening ink & contrast..."
                                        else -> "Drag divider to compare Original vs. Super Doc"
                                    },
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(enabled = !isSaving, onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = colors.textSecondary)
                        }
                    }

                    // Before / After Interactive Comparison Frame
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0B0D12))
                            .border(1.dp, cardBorder, RoundedCornerShape(18.dp))
                    ) {
                        val boxW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                        val orig = sourcePreview
                        val enh = enhancedPreview

                        if (orig != null) {
                            // Bottom layer: Enhanced Super Doc (Right side)
                            if (enh != null) {
                                Image(
                                    bitmap = enh.asImageBitmap(),
                                    contentDescription = "Super Document",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Image(
                                    bitmap = orig.asImageBitmap(),
                                    contentDescription = "Original",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }

                            // Left clipped Original layer
                            if (enh != null) {
                                Image(
                                    bitmap = orig.asImageBitmap(),
                                    contentDescription = "Original Preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .drawWithContent {
                                            clipRect(right = size.width * splitFraction) {
                                                this@drawWithContent.drawContent()
                                            }
                                        }
                                )

                                // Draggable divider line + knob
                                val dividerX = (boxW * splitFraction).roundToInt()
                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(dividerX - 18, 0) }
                                        .width(36.dp)
                                        .fillMaxHeight()
                                        .pointerInput(boxW) {
                                            detectHorizontalDragGestures { change, dragAmount ->
                                                change.consume()
                                                splitFraction = (splitFraction + dragAmount / boxW).coerceIn(0.06f, 0.94f)
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(2.dp)
                                            .fillMaxHeight()
                                            .background(Color.White.copy(alpha = 0.92f))
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xE816161B))
                                            .border(1.5.dp, Color.White, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("<|>", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // Badges
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Original", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF0284C7).copy(alpha = 0.85f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text("Super Doc", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (isEnhancing) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .clip(CircleShape)
                                    .background(Color(0xE611131A))
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color(0xFF38BDF8)
                                    )
                                    Text("Enhancing Clarity...", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    // 3 Preset Mode Pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SuperDocPreset.entries.forEach { preset ->
                            val active = selectedPreset == preset
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) Color(0xFF38BDF8).copy(alpha = 0.22f) else tileFill)
                                    .border(
                                        1.dp,
                                        if (active) Color(0xFF38BDF8) else cardBorder,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .clickable(enabled = !isSaving) { selectedPreset = preset }
                                    .padding(horizontal = 6.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = preset.label,
                                    color = colors.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Action Row: Export PDF + Save Super Doc
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isEnhancing && !isSaving && enhancedPreview != null,
                            onClick = {
                                val bmp = enhancedPreview ?: return@OutlinedButton
                                onExportPdfRequested(bmp.copy(bmp.config ?: Bitmap.Config.ARGB_8888, false))
                            },
                            modifier = Modifier.height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, cardBorder)
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, tint = Color(0xFFF87171), modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export PDF", color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                        }

                        Button(
                            enabled = !isEnhancing && !isSaving && enhancedPreview != null,
                            onClick = {
                                val bmp = enhancedPreview ?: return@Button
                                isSaving = true
                                scope.launch {
                                    val saved = DocumentAndSlidesExportEngine.saveSuperDocumentBitmap(
                                        context = context,
                                        enhanced = bmp,
                                        sourceFilename = item.filename
                                    )
                                    val newId = if (saved != null) {
                                        withContext(Dispatchers.IO) {
                                            MediaRepository.getInstance(context).insertOptimisticSavedCopyFromUri(saved.uri.toString())?.id
                                        }
                                    } else null
                                    isSaving = false
                                    if (saved != null) {
                                        onSavedSuperDoc(saved, newId)
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF22C55E),
                                contentColor = Color.Black
                            )
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(color = Color.Black, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Saving...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save Super Doc", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
