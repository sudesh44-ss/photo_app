package com.example.photo.ui.screens.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class PausedOcrTextBlock(
    val text: String,
    val normLeft: Float,
    val normTop: Float,
    val normRight: Float,
    val normBottom: Float,
    val detectedUrl: String? = null,
    val detectedPhone: String? = null
)

object PausedFrameOcrEngine {

    private val URL_REGEX = Regex(
        """((?:https?://|www\.)[^\s]+|[a-zA-Z0-9.-]+\.(?:com|org|net|edu|io|dev|in|ai)/[^\s]*)""",
        RegexOption.IGNORE_CASE
    )
    private val PHONE_REGEX = Regex("""(\+?\d[\d\s\-]{7,14}\d)""")

    fun extractFirstUrl(text: String): String? {
        val m = URL_REGEX.find(text)?.value ?: return null
        return if (m.startsWith("http", ignoreCase = true)) m else "https://$m"
    }

    fun extractFirstPhone(text: String): String? {
        val raw = PHONE_REGEX.find(text)?.value ?: return null
        val digits = raw.filter { it.isDigit() || it == '+' }
        return if (digits.count { it.isDigit() } >= 8) digits else null
    }

    suspend fun recognizeFrameTextBlocks(
        context: Context,
        videoUri: Uri,
        filePath: String,
        positionMs: Long
    ): List<PausedOcrTextBlock> = withContext(Dispatchers.Default) {
        val appContext = context.applicationContext ?: context
        val frameBitmap = extractPausedFrameBitmap(appContext, videoUri, filePath, positionMs)
            ?: return@withContext emptyList()
        try {
            recognizeFromBitmap(frameBitmap)
        } finally {
            if (!frameBitmap.isRecycled) frameBitmap.recycle()
        }
    }

    suspend fun extractPausedFrameShareUri(
        context: Context,
        videoUri: Uri,
        filePath: String,
        positionMs: Long
    ): Uri? = withContext(Dispatchers.Default) {
        val appContext = context.applicationContext ?: context
        val bitmap = extractPausedFrameBitmap(appContext, videoUri, filePath, positionMs)
            ?: return@withContext null
        try {
            withContext(Dispatchers.IO) {
                val exportDir = File(appContext.cacheDir, "shared_exports").apply { mkdirs() }
                val outFile = File(exportDir, "glimpse_lens_paused_frame.jpg")
                FileOutputStream(outFile).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream)
                }
                FileProvider.getUriForFile(
                    appContext,
                    "${appContext.packageName}.fileprovider",
                    outFile
                )
            }
        } catch (_: Throwable) {
            null
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private fun extractPausedFrameBitmap(
        context: Context,
        videoUri: Uri,
        filePath: String,
        positionMs: Long
    ): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            if (filePath.isNotBlank() && File(filePath).exists()) {
                retriever.setDataSource(filePath)
            } else {
                retriever.setDataSource(context, videoUri)
            }
            val us = positionMs.coerceAtLeast(0L) * 1000L
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                runCatching {
                    retriever.getScaledFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST, 1280, 1280)
                }.getOrNull() ?: runCatching {
                    retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull()
            } else {
                runCatching {
                    retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: retriever.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull()
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun recognizeFromBitmap(bitmap: Bitmap): List<PausedOcrTextBlock> {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val w = bitmap.width.toFloat().coerceAtLeast(1f)
        val h = bitmap.height.toFloat().coerceAtLeast(1f)
        return try {
            val result = suspendCancellableCoroutine<com.google.mlkit.vision.text.Text?> { cont ->
                recognizer.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { txt -> if (cont.isActive) cont.resume(txt) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            } ?: return emptyList()

            result.textBlocks.mapNotNull { block ->
                val txt = block.text.trim()
                val box = block.boundingBox ?: return@mapNotNull null
                if (txt.length < 2) return@mapNotNull null
                PausedOcrTextBlock(
                    text = txt,
                    normLeft = (box.left / w).coerceIn(0f, 0.98f),
                    normTop = (box.top / h).coerceIn(0f, 0.98f),
                    normRight = (box.right / w).coerceIn(0.02f, 1f),
                    normBottom = (box.bottom / h).coerceIn(0.02f, 1f),
                    detectedUrl = extractFirstUrl(txt),
                    detectedPhone = extractFirstPhone(txt)
                )
            }
        } catch (_: Throwable) {
            emptyList()
        } finally {
            runCatching { recognizer.close() }
        }
    }

    suspend fun translateOnDevice(text: String, targetLocaleLang: String = Locale.getDefault().language): String? =
        withContext(Dispatchers.IO) {
            val targetCode = TranslateLanguage.fromLanguageTag(targetLocaleLang)
                ?: TranslateLanguage.HINDI
            val sourceCode = if (targetCode == TranslateLanguage.ENGLISH) {
                TranslateLanguage.HINDI
            } else {
                TranslateLanguage.ENGLISH
            }
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(sourceCode)
                .setTargetLanguage(targetCode)
                .build()
            val translator = Translation.getClient(options)
            try {
                val downloaded = suspendCancellableCoroutine<Boolean> { cont ->
                    translator.downloadModelIfNeeded()
                        .addOnSuccessListener { if (cont.isActive) cont.resume(true) }
                        .addOnFailureListener { if (cont.isActive) cont.resume(false) }
                }
                if (!downloaded) return@withContext null
                suspendCancellableCoroutine<String?> { cont ->
                    translator.translate(text)
                        .addOnSuccessListener { translated -> if (cont.isActive) cont.resume(translated) }
                        .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                }
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { translator.close() }
            }
        }
}

/**
 * Interactive Paused-Frame OCR Overlay (`Copy`, `Translate`, `Open Link` / `Call`)
 * activated automatically on `ML Kit TextRecognition` when video playback pauses.
 */
@Composable
fun PausedFrameOcrOverlay(
    visible: Boolean,
    videoUri: Uri,
    filePath: String,
    pausedPositionMs: Long,
    onRequestClearSelection: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var detectedBlocks by remember(videoUri, pausedPositionMs) {
        mutableStateOf<List<PausedOcrTextBlock>>(emptyList())
    }
    var selectedBlock by remember(videoUri, pausedPositionMs) {
        mutableStateOf<PausedOcrTextBlock?>(null)
    }
    var translatedPreview by remember(selectedBlock) { mutableStateOf<String?>(null) }
    var isTranslating by remember(selectedBlock) { mutableStateOf(false) }

    LaunchedEffect(visible, videoUri, pausedPositionMs) {
        if (!visible) {
            detectedBlocks = emptyList()
            selectedBlock = null
            return@LaunchedEffect
        }
        detectedBlocks = PausedFrameOcrEngine.recognizeFrameTextBlocks(
            context = context,
            videoUri = videoUri,
            filePath = filePath,
            positionMs = pausedPositionMs
        )
    }

    AnimatedVisibility(
        visible = visible && detectedBlocks.isNotEmpty(),
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val widthPx = with(density) { maxWidth.toPx() }
            val heightPx = with(density) { maxHeight.toPx() }

            detectedBlocks.forEach { block ->
                val isSelected = selectedBlock == block
                val bx = (block.normLeft * widthPx).roundToInt()
                val by = (block.normTop * heightPx).roundToInt()
                val bwDp = with(density) { ((block.normRight - block.normLeft) * widthPx).coerceAtLeast(24f).toDp() }
                val bhDp = with(density) { ((block.normBottom - block.normTop) * heightPx).coerceAtLeast(18f).toDp() }

                Box(
                    modifier = Modifier
                        .offset { IntOffset(bx, by) }
                        .size(width = bwDp, height = bhDp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isSelected) Color(0xFF38BDF8).copy(alpha = 0.28f)
                            else Color.White.copy(alpha = 0.08f)
                        )
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) Color(0xFF38BDF8) else Color.White.copy(alpha = 0.36f),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable {
                            selectedBlock = if (isSelected) null else block
                        }
                )
            }

            selectedBlock?.let { chosen ->
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 92.dp)
                        .widthIn(max = 420.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xEE101218))
                        .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(18.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = translatedPreview ?: chosen.text,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = Color.White,
                                fontSize = 12.sp
                            ),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .clickable {
                                    selectedBlock = null
                                    onRequestClearSelection()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Close OCR selection",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PausedOcrActionPill(
                            icon = Icons.Outlined.ContentCopy,
                            label = "Copy",
                            onClick = {
                                val textToCopy = translatedPreview ?: chosen.text
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Video Frame Text", textToCopy))
                                Toast.makeText(context, "Frame text copied", Toast.LENGTH_SHORT).show()
                            }
                        )
                        PausedOcrActionPill(
                            icon = Icons.Outlined.Translate,
                            label = if (isTranslating) "Translating..." else "Translate",
                            isBusy = isTranslating,
                            onClick = {
                                if (!isTranslating) {
                                    isTranslating = true
                                    scope.launch {
                                        val res = PausedFrameOcrEngine.translateOnDevice(chosen.text)
                                        isTranslating = false
                                        if (res != null) {
                                            translatedPreview = res
                                        } else {
                                            Toast.makeText(
                                                context,
                                                "Download offline translation pack or check connectivity once",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                            }
                        )
                        chosen.detectedUrl?.let { url ->
                            PausedOcrActionPill(
                                icon = Icons.Outlined.OpenInBrowser,
                                label = "Open Link",
                                onClick = {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    runCatching { context.startActivity(intent) }
                                }
                            )
                        }
                        chosen.detectedPhone?.let { phone ->
                            PausedOcrActionPill(
                                icon = Icons.Outlined.Phone,
                                label = "Call",
                                onClick = {
                                    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    runCatching { context.startActivity(intent) }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PausedOcrActionPill(
    icon: ImageVector,
    label: String,
    isBusy: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .clickable(enabled = !isBusy, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isBusy) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 1.5.dp,
                modifier = Modifier.size(12.dp)
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp
            )
        )
    }
}
