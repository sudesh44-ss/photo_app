package com.example.photo.engine.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class WatermarkPosition(val label: String) {
    BOTTOM_RIGHT("Bottom-Right"),
    BOTTOM_LEFT("Bottom-Left"),
    CENTER("Center")
}

enum class WatermarkFontStyle(val label: String) {
    SIGNATURE_SCRIPT("Script"),
    CLASSIC_SERIF("Serif"),
    MODERN_SANS("Clean Sans"),
    MONO_STAMP("Mono Stamp")
}

data class WatermarkConfig(
    val text: String = "© Glimpse",
    val logoUri: Uri? = null,
    val position: WatermarkPosition = WatermarkPosition.BOTTOM_RIGHT,
    val opacity: Float = 0.78f,
    val fontStyle: WatermarkFontStyle = WatermarkFontStyle.SIGNATURE_SCRIPT,
    val scaleFraction: Float = 0.042f
)

data class StampOrigin(
    val x: Float,
    val y: Float
)

data class BatchWatermarkResult(
    val exportedCount: Int,
    val outputUris: List<Uri>,
    val folderDisplay: String = "Pictures/Glimpse_Watermarked"
)

/**
 * Feature 9 (Part B - Batch 3): Batch Watermark & Signature Stamp Studio.
 *
 * Applies customizable signature text (with drop shadow) and/or a transparent PNG logo across
 * 1 to 30 selected photos and saves results to `Pictures/Glimpse_Watermarked/`.
 */
object BatchWatermarkStudio {

    const val MAX_BATCH_SIZE = 30

    fun computeStampOrigin(
        canvasWidth: Int,
        canvasHeight: Int,
        stampWidth: Float,
        stampHeight: Float,
        marginPx: Float,
        position: WatermarkPosition
    ): StampOrigin {
        return when (position) {
            WatermarkPosition.BOTTOM_RIGHT -> StampOrigin(
                x = (canvasWidth - stampWidth - marginPx).coerceAtLeast(marginPx),
                y = (canvasHeight - stampHeight - marginPx).coerceAtLeast(marginPx)
            )
            WatermarkPosition.BOTTOM_LEFT -> StampOrigin(
                x = marginPx,
                y = (canvasHeight - stampHeight - marginPx).coerceAtLeast(marginPx)
            )
            WatermarkPosition.CENTER -> StampOrigin(
                x = ((canvasWidth - stampWidth) * 0.5f).coerceAtLeast(0f),
                y = ((canvasHeight - stampHeight) * 0.5f).coerceAtLeast(0f)
            )
        }
    }

    fun applyWatermarkToBitmap(
        source: Bitmap,
        config: WatermarkConfig,
        logoBitmap: Bitmap? = null
    ): Bitmap {
        val out = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val minDim = min(out.width, out.height).toFloat().coerceAtLeast(100f)
        val alphaInt = (config.opacity.coerceIn(0.1f, 1.0f) * 255f).roundToInt().coerceIn(25, 255)
        val marginPx = (minDim * 0.036f).coerceAtLeast(16f)

        if (logoBitmap != null && logoBitmap.width > 0 && logoBitmap.height > 0) {
            val targetLogoWidth = (minDim * 0.18f).coerceAtLeast(64f)
            val aspect = logoBitmap.height.toFloat() / logoBitmap.width.toFloat()
            val targetLogoHeight = (targetLogoWidth * aspect).coerceAtLeast(24f)
            val origin = computeStampOrigin(
                canvasWidth = out.width,
                canvasHeight = out.height,
                stampWidth = targetLogoWidth,
                stampHeight = targetLogoHeight,
                marginPx = marginPx,
                position = config.position
            )
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = alphaInt
            }
            val dest = android.graphics.RectF(
                origin.x,
                origin.y,
                origin.x + targetLogoWidth,
                origin.y + targetLogoHeight
            )
            canvas.drawBitmap(logoBitmap, null, dest, paint)
            return out
        }

        val text = config.text.trim()
        if (text.isEmpty()) return out

        val typeface = when (config.fontStyle) {
            WatermarkFontStyle.SIGNATURE_SCRIPT -> Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
            WatermarkFontStyle.CLASSIC_SERIF -> Typeface.create(Typeface.SERIF, Typeface.NORMAL)
            WatermarkFontStyle.MODERN_SANS -> Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            WatermarkFontStyle.MONO_STAMP -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val textSizePx = (minDim * config.scaleFraction.coerceIn(0.025f, 0.09f)).coerceAtLeast(22f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            alpha = alphaInt
            textSize = textSizePx
            this.typeface = typeface
            setShadowLayer(
                max(3f, textSizePx * 0.12f),
                0f,
                max(2f, textSizePx * 0.06f),
                android.graphics.Color.argb((alphaInt * 0.85f).roundToInt(), 0, 0, 0)
            )
        }
        val bounds = Rect()
        paint.getTextBounds(text, 0, text.length, bounds)
        val stampW = max(paint.measureText(text), bounds.width().toFloat())
        val stampH = bounds.height().toFloat().coerceAtLeast(textSizePx * 0.8f)

        val origin = computeStampOrigin(
            canvasWidth = out.width,
            canvasHeight = out.height,
            stampWidth = stampW,
            stampHeight = stampH,
            marginPx = marginPx,
            position = config.position
        )
        canvas.drawText(text, origin.x, origin.y + stampH, paint)
        return out
    }

    suspend fun applyWatermarkSingleFast(
        context: Context,
        item: ScreenshotItem,
        config: WatermarkConfig
    ): Uri? {
        val appCtx = context.applicationContext ?: context
        val jpegBytes = withContext(Dispatchers.Default) {
            val logoBitmap = config.logoUri?.let { uri ->
                runCatching {
                    appCtx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }
            val src = ImageEditorPipeline.decodeBoundedBitmap(appCtx, item.uri, item.filePath, 2048, item.id)
                ?: run {
                    logoBitmap?.recycle()
                    return@withContext null
                }
            val stamped = applyWatermarkToBitmap(src, config, logoBitmap)
            logoBitmap?.recycle()
            if (stamped !== src) src.recycle()
            try {
                ByteArrayOutputStream().use { bos ->
                    stamped.compress(Bitmap.CompressFormat.JPEG, 94, bos)
                    bos.toByteArray()
                }
            } finally {
                if (!stamped.isRecycled) stamped.recycle()
            }
        } ?: return null
        return withContext(Dispatchers.IO) {
            writeStampedBytesToGallery(appCtx, jpegBytes, item.filename)
        }
    }

    suspend fun applyWatermarkBatchToPictures(
        context: Context,
        items: List<ScreenshotItem>,
        config: WatermarkConfig,
        onProgress: (Float) -> Unit = {}
    ): BatchWatermarkResult {
        val batch = items.filter { !it.isVideo }.take(MAX_BATCH_SIZE)
        if (batch.isEmpty()) return BatchWatermarkResult(0, emptyList())

        val appCtx = context.applicationContext ?: context
        val logoBitmap = withContext(Dispatchers.IO) {
            config.logoUri?.let { uri ->
                runCatching {
                    appCtx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }
        }

        val savedUris = mutableListOf<Uri>()
        try {
            batch.forEachIndexed { idx, item ->
                val jpegBytes = withContext(Dispatchers.Default) {
                    val src = ImageEditorPipeline.decodeBoundedBitmap(appCtx, item.uri, item.filePath, 2200, item.id)
                        ?: return@withContext null
                    val stamped = applyWatermarkToBitmap(src, config, logoBitmap)
                    if (stamped !== src) src.recycle()
                    try {
                        ByteArrayOutputStream().use { bos ->
                            stamped.compress(Bitmap.CompressFormat.JPEG, 94, bos)
                            bos.toByteArray()
                        }
                    } finally {
                        if (!stamped.isRecycled) stamped.recycle()
                    }
                }
                if (jpegBytes != null) {
                    val outUri = withContext(Dispatchers.IO) {
                        writeStampedBytesToGallery(appCtx, jpegBytes, item.filename)
                    }
                    if (outUri != null) savedUris += outUri
                }
                onProgress(((idx + 1).toFloat() / batch.size.toFloat()).coerceIn(0f, 1f))
            }
        } finally {
            logoBitmap?.recycle()
        }
        return BatchWatermarkResult(exportedCount = savedUris.size, outputUris = savedUris)
    }

    private fun writeStampedBytesToGallery(context: Context, bytes: ByteArray, baseFileName: String): Uri? {
        val safe = baseFileName.substringBeforeLast(".").replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "Glimpse" }
        val fileName = "${safe}_WM_${System.currentTimeMillis()}.jpg"

        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Glimpse_Watermarked")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return runCatching {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                    null,
                    null
                )
            }
            uri
        }.onFailure {
            runCatching { resolver.delete(uri, null, null) }
        }.getOrNull()
    }
}

@Composable
fun BatchWatermarkDialog(
    items: List<ScreenshotItem>,
    onDismiss: () -> Unit,
    onCompleted: (BatchWatermarkResult) -> Unit,
    onApplyNonBlocking: ((WatermarkConfig) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalAppColors.current
    val isDark = colors.isDark

    val surfaceContainer = if (isDark) Color(0xF518181D) else Color(0xF8F8FAFC)
    val labelColor = if (isDark) Color(0xFFB4B4BE) else Color(0xFF475569)
    val inputTextColor = if (isDark) Color(0xFFF4F4F6) else Color(0xFF0F172A)
    val placeholderColor = if (isDark) Color(0xFF9CA3AF) else Color(0xFF64748B)
    val cardTileFill = if (isDark) Color.White.copy(alpha = 0.09f) else Color(0xFFE2E8F0)
    val cardTileBorder = if (isDark) Color.White.copy(alpha = 0.18f) else Color(0xFFCBD5E1)

    val validCount = items.count { !it.isVideo }.coerceAtMost(BatchWatermarkStudio.MAX_BATCH_SIZE)
    var signatureText by remember { mutableStateOf("© Shot on Glimpse") }
    var selectedLogoUri by remember { mutableStateOf<Uri?>(null) }
    var position by remember { mutableStateOf(WatermarkPosition.BOTTOM_RIGHT) }
    var fontStyle by remember { mutableStateOf(WatermarkFontStyle.SIGNATURE_SCRIPT) }
    var opacity by remember { mutableFloatStateOf(0.80f) }
    var isWorking by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) selectedLogoUri = uri
    }

    com.example.photo.ui.components.GlimpseAlertDialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        containerColor = surfaceContainer,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.border(
            1.dp,
            if (isDark) Color.White.copy(alpha = 0.14f) else Color(0xFFCBD5E1),
            RoundedCornerShape(24.dp)
        ),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF38BDF8).copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoFixHigh,
                        contentDescription = null,
                        tint = if (isDark) Color(0xFF7DD3FC) else Color(0xFF0284C7),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = "Watermark Studio",
                        color = inputTextColor,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp
                    )
                    Text(
                        text = "Stamp $validCount photo${if (validCount == 1) "" else "s"} -> Pictures/Glimpse_Watermarked",
                        color = labelColor,
                        fontSize = 11.5.sp
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
                OutlinedTextField(
                    value = signatureText,
                    onValueChange = { signatureText = it.take(48) },
                    enabled = !isWorking && selectedLogoUri == null,
                    label = { Text("Signature Text", color = labelColor) },
                    placeholder = { Text("© Shot on Glimpse", color = placeholderColor) },
                    trailingIcon = {
                        if (signatureText.isNotEmpty() && !isWorking && selectedLogoUri == null) {
                            IconButton(
                                onClick = { signatureText = "" },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear Signature Text",
                                    tint = labelColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = inputTextColor,
                        unfocusedTextColor = inputTextColor,
                        focusedContainerColor = if (isDark) Color(0xFF1F222C) else Color.White,
                        unfocusedContainerColor = if (isDark) Color(0xFF1B1D26) else Color.White,
                        focusedBorderColor = Color(0xFF38BDF8),
                        unfocusedBorderColor = if (isDark) Color.White.copy(alpha = 0.28f) else Color(0xFFCBD5E1),
                        cursorColor = Color(0xFF38BDF8)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                // Live Mini Stamp Preview Strip (`103431.jpg`)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Live Stamp Preview", color = labelColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    val previewAlignment = when (position) {
                        WatermarkPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
                        WatermarkPosition.BOTTOM_LEFT -> Alignment.BottomStart
                        WatermarkPosition.CENTER -> Alignment.Center
                    }
                    val previewFontFamily = when (fontStyle) {
                        WatermarkFontStyle.SIGNATURE_SCRIPT, WatermarkFontStyle.CLASSIC_SERIF -> FontFamily.Serif
                        WatermarkFontStyle.MONO_STAMP -> FontFamily.Monospace
                        WatermarkFontStyle.MODERN_SANS -> FontFamily.SansSerif
                    }
                    val previewFontStyle = if (fontStyle == WatermarkFontStyle.SIGNATURE_SCRIPT) FontStyle.Italic else FontStyle.Normal
                    val previewFontWeight = if (fontStyle == WatermarkFontStyle.CLASSIC_SERIF) FontWeight.Normal else FontWeight.Bold
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF1E293B), Color(0xFF0F172A), Color(0xFF1E1B4B))
                                )
                            )
                            .border(1.dp, cardTileBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        contentAlignment = previewAlignment
                    ) {
                        if (selectedLogoUri != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = opacity * 0.22f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Image,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = opacity),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "PNG Logo Stamp",
                                    color = Color.White.copy(alpha = opacity),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        } else {
                            Text(
                                text = signatureText.ifBlank { "© Shot on Glimpse" },
                                color = Color.White.copy(alpha = opacity),
                                fontSize = 12.5.sp,
                                fontFamily = previewFontFamily,
                                fontStyle = previewFontStyle,
                                fontWeight = previewFontWeight,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(cardTileFill)
                        .border(1.dp, cardTileBorder, RoundedCornerShape(12.dp))
                        .clickable(enabled = !isWorking) {
                            if (selectedLogoUri != null) selectedLogoUri = null
                            else logoPickerLauncher.launch("image/png")
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = null,
                        tint = if (isDark) Color(0xFF7DD3FC) else Color(0xFF0284C7),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (selectedLogoUri != null) "Custom PNG Logo Selected (Tap to clear)" else "Pick Custom PNG Logo (Optional)",
                        color = inputTextColor,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Text("Placement", color = labelColor, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WatermarkPosition.entries.forEach { pos ->
                        val active = position == pos
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) Color(0xFF38BDF8).copy(alpha = 0.24f) else cardTileFill)
                                .border(
                                    1.dp,
                                    if (active) Color(0xFF38BDF8) else cardTileBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable(enabled = !isWorking) { position = pos }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(pos.label, color = inputTextColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                if (selectedLogoUri == null) {
                    Text("Font Style", color = labelColor, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WatermarkFontStyle.entries.forEach { style ->
                            val active = fontStyle == style
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) Color(0xFF38BDF8).copy(alpha = 0.24f) else cardTileFill)
                                    .border(
                                        1.dp,
                                        if (active) Color(0xFF38BDF8) else cardTileBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable(enabled = !isWorking) { fontStyle = style }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(style.label, color = inputTextColor, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Column {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Opacity", color = labelColor, fontSize = 11.5.sp)
                        Text(
                            text = "${(opacity * 100).roundToInt()}%",
                            color = if (isDark) Color(0xFFBAE6FD) else Color(0xFF0284C7),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Slider(
                        value = opacity,
                        onValueChange = { opacity = it },
                        enabled = !isWorking,
                        valueRange = 0.2f..1.0f,
                        colors = SliderDefaults.colors(thumbColor = Color(0xFF38BDF8), activeTrackColor = Color(0xFF38BDF8))
                    )
                }

                if (isWorking) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                            color = Color(0xFF38BDF8),
                            trackColor = cardTileBorder
                        )
                        Text(
                            text = "Stamping (${(progress * 100).roundToInt()}%)...",
                            color = if (isDark) Color(0xFFBAE6FD) else Color(0xFF0284C7),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isWorking && validCount > 0 && (selectedLogoUri != null || signatureText.isNotBlank()),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                onClick = {
                    val config = WatermarkConfig(
                        text = signatureText,
                        logoUri = selectedLogoUri,
                        position = position,
                        opacity = opacity,
                        fontStyle = fontStyle
                    )
                    if (onApplyNonBlocking != null && items.size == 1) {
                        onApplyNonBlocking(config)
                        return@Button
                    }
                    isWorking = true
                    progress = 0f
                    scope.launch {
                        val res = BatchWatermarkStudio.applyWatermarkBatchToPictures(
                            context = context,
                            items = items,
                            config = config,
                            onProgress = { progress = it }
                        )
                        isWorking = false
                        if (res.exportedCount > 0) {
                            onCompleted(res)
                        } else {
                            Toast.makeText(context, "Unable to export watermarked photos", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            ) {
                Text(if (isWorking) "Working..." else "Apply Stamp", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            if (!isWorking) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = labelColor)
                }
            }
        }
    )
}
