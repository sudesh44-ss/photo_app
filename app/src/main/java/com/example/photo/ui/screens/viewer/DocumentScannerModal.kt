package com.example.photo.ui.screens.viewer

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.photo.engine.viewer.DocumentCornersNorm
import com.example.photo.engine.viewer.DocumentScanEnhancementMode
import com.example.photo.engine.viewer.DocumentScannerProcessor
import com.example.photo.engine.viewer.NormPointF
import com.example.photo.engine.viewer.ViewerExportResult
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot

/**
 * Interactive Full-Screen Auto-Perspective Document Scanner & Shadow Remover Modal
 * with 4 draggable corners, live perspective warp + shadow clean preview, Save Image & Export PDF.
 */
@Composable
fun DocumentScannerModal(
    item: ScreenshotItem,
    onExported: (ViewerExportResult) -> Unit,
    onError: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var sourceBitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var corners by remember(item.id) { mutableStateOf(DocumentCornersNorm()) }
    var mode by remember { mutableStateOf(DocumentScanEnhancementMode.CLEAN_COLOR) }
    var previewWarped by remember { mutableStateOf(false) }
    var warpedPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isProcessing by remember { mutableStateOf(true) }
    var isExporting by remember { mutableStateOf(false) }
    var showPdfLocationSheet by remember { mutableStateOf(false) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var activeHandleIdx by remember { mutableIntStateOf(-1) }

    LaunchedEffect(item.id) {
        isProcessing = true
        val loaded = DocumentScannerProcessor.loadSourceBitmap(context, item, maxDim = 2048)
        if (loaded != null) {
            val autoCorners = withContext(Dispatchers.Default) {
                DocumentScannerProcessor.detectInitialCorners(loaded)
            }
            sourceBitmap = loaded
            corners = autoCorners
        } else {
            onError("Unable to load document image")
            onDismiss()
        }
        isProcessing = false
    }

    LaunchedEffect(previewWarped, corners, mode, sourceBitmap) {
        val src = sourceBitmap ?: return@LaunchedEffect
        if (previewWarped) {
            isProcessing = true
            warpedPreviewBitmap = withContext(Dispatchers.Default) {
                DocumentScannerProcessor.warpAndEnhanceDocument(src, corners, mode)
            }
            isProcessing = false
        }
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
            // Top bar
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
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close scanner",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Clean Document",
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        )
                        Text(
                            text = if (previewWarped) "Perspective flattened & shadow-cleaned" else "Drag corners to align paper borders",
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 11.sp
                            )
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (previewWarped) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.14f))
                        .clickable { previewWarped = !previewWarped }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = if (previewWarped) "Adjust Corners" else "Preview Clean",
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (previewWarped) Color.Black else Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }

            // Canvas Stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF0E1016))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center
            ) {
                val activeDisplay = if (previewWarped) warpedPreviewBitmap else sourceBitmap
                if (activeDisplay != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { canvasSize = it }
                            .then(
                                if (!previewWarped) {
                                    Modifier.pointerInput(sourceBitmap, canvasSize) {
                                        val touchRadiusPx = with(density) { 46.dp.toPx() }
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                                                val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                                                val pts = corners.asList().map { Offset(it.x * w, it.y * h) }
                                                var bestIdx = -1
                                                var bestDist = touchRadiusPx
                                                pts.forEachIndexed { idx, pt ->
                                                    val d = hypot(pt.x - start.x, pt.y - start.y)
                                                    if (d < bestDist) {
                                                        bestDist = d
                                                        bestIdx = idx
                                                    }
                                                }
                                                activeHandleIdx = bestIdx
                                            },
                                            onDrag = { change, dragAmount ->
                                                if (activeHandleIdx in 0..3) {
                                                    change.consume()
                                                    val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                                                    val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                                                    val cur = corners.asList()[activeHandleIdx]
                                                    corners = corners.withCornerUpdated(
                                                        activeHandleIdx,
                                                        NormPointF(
                                                            cur.x + dragAmount.x / w,
                                                            cur.y + dragAmount.y / h
                                                        )
                                                    )
                                                }
                                            },
                                            onDragEnd = { activeHandleIdx = -1 },
                                            onDragCancel = { activeHandleIdx = -1 }
                                        )
                                    }
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        Image(
                            bitmap = activeDisplay.asImageBitmap(),
                            contentDescription = "Document scan stage",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (!previewWarped) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val pts = corners.asList().map { Offset(it.x * size.width, it.y * size.height) }
                                if (pts.size == 4) {
                                    val path = Path().apply {
                                        moveTo(pts[0].x, pts[0].y)
                                        lineTo(pts[1].x, pts[1].y)
                                        lineTo(pts[2].x, pts[2].y)
                                        lineTo(pts[3].x, pts[3].y)
                                        close()
                                    }
                                    drawPath(
                                        path = path,
                                        color = Color(0xFF34D399),
                                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                    pts.forEachIndexed { idx, pt ->
                                        val isActive = idx == activeHandleIdx
                                        drawCircle(
                                            color = if (isActive) Color(0xFF38BDF8) else Color(0xFF34D399),
                                            radius = if (isActive) 13.dp.toPx() else 10.dp.toPx(),
                                            center = pt
                                        )
                                        drawCircle(
                                            color = Color.White,
                                            radius = if (isActive) 6.dp.toPx() else 5.dp.toPx(),
                                            center = pt
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                if (isProcessing || isExporting) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(16.dp)
                    ) {
                        CircularProgressIndicator(color = Color(0xFF34D399), strokeWidth = 2.5.dp)
                    }
                }
            }

            // Enhancement Mode Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DocumentScanEnhancementMode.entries.forEach { option ->
                    val selected = option == mode
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color.White.copy(alpha = 0.10f))
                            .border(
                                1.dp,
                                if (selected) Color.White else Color.White.copy(alpha = 0.16f),
                                CircleShape
                            )
                            .clickable {
                                mode = option
                                if (!previewWarped) previewWarped = true
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = if (selected) Color.Black else Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        )
                    }
                }
            }

            // Export Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    enabled = sourceBitmap != null && !isExporting,
                    onClick = { showPdfLocationSheet = true },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PictureAsPdf,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Export PDF", color = Color.White, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    enabled = sourceBitmap != null && !isExporting,
                    onClick = {
                        val src = sourceBitmap ?: return@Button
                        isExporting = true
                        scope.launch {
                            val warped = withContext(Dispatchers.Default) {
                                DocumentScannerProcessor.warpAndEnhanceDocument(src, corners, mode)
                            }
                            val exported = DocumentScannerProcessor.exportEnhancedImage(
                                context = context,
                                scannedBitmap = warped,
                                baseTitle = item.filename.substringBeforeLast('.')
                            )
                            isExporting = false
                            if (exported != null) onExported(exported) else onError("Image save failed")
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
                    Icon(
                        imageVector = Icons.Outlined.SaveAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Save Enhanced", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showPdfLocationSheet && sourceBitmap != null) {
        PdfExportLocationSheet(
            defaultBaseFileName = item.filename.substringBeforeLast('.'),
            prepareBitmap = {
                val src = sourceBitmap ?: return@PdfExportLocationSheet null
                withContext(Dispatchers.Default) {
                    DocumentScannerProcessor.warpAndEnhanceDocument(src, corners, mode)
                }
            },
            onExported = { exported ->
                showPdfLocationSheet = false
                onExported(exported)
            },
            onError = onError,
            onDismiss = { showPdfLocationSheet = false }
        )
    }
}
