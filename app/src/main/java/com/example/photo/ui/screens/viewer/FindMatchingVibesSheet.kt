package com.example.photo.ui.screens.viewer

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.photo.data.MediaRepository
import com.example.photo.engine.ai.SemanticVisionEngine
import com.example.photo.engine.editor.ImageEditorPipeline
import com.example.photo.model.ScreenshotItem
import com.example.photo.ui.theme.LocalAppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class MatchingVibeCandidate(
    val item: ScreenshotItem,
    val score: Float,
    val matchLabel: String
)

/**
 * Feature 10 (Part B - Batch 3): Smart "Similar Aesthetic / Same Outfit" Scorer combining
 * MobileCLIP visual cosine similarity, dominant HSV color-palette histogram cosine, and
 * same-day / golden-hour temporal proximity boost.
 */
object MatchingVibeScorer {

    fun computeDominantColorHistogram(bitmap: Bitmap, gridSamples: Int = 16): FloatArray {
        val bins = FloatArray(14) // 12 hue buckets + dark/neutral bucket + bright/white bucket
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)
        val stepX = (w / gridSamples).coerceAtLeast(1)
        val stepY = (h / gridSamples).coerceAtLeast(1)
        val hsv = FloatArray(3)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val px = bitmap.getPixel(x, y)
                android.graphics.Color.colorToHSV(px, hsv)
                val hue = hsv[0]
                val sat = hsv[1]
                val valB = hsv[2]
                when {
                    sat < 0.14f && valB < 0.35f -> bins[12] += 1f
                    sat < 0.14f -> bins[13] += 1f
                    else -> {
                        val hueBin = ((hue / 30f).toInt()).coerceIn(0, 11)
                        bins[hueBin] += 1f
                    }
                }
                x += stepX
            }
            y += stepY
        }
        return normalizeHistogram(bins)
    }

    fun normalizeHistogram(bins: FloatArray): FloatArray {
        var normSq = 0f
        for (v in bins) normSq += v * v
        val norm = sqrt(normSq).coerceAtLeast(1e-5f)
        return FloatArray(bins.size) { idx -> bins[idx] / norm }
    }

    fun histogramCosine(a: FloatArray, b: FloatArray): Float {
        if (a.size != b.size || a.isEmpty()) return 0f
        var dot = 0f
        for (i in a.indices) dot += a[i] * b[i]
        return dot.coerceIn(0f, 1f)
    }

    fun computeVibeMatchScore(
        visualCosine: Float,
        colorCosine: Float,
        timestampDeltaMs: Long
    ): Float {
        val absHours = abs(timestampDeltaMs) / 3_600_000f
        val temporalBoost = (1f - (absHours / 24f)).coerceIn(0f, 1f)
        val blended = when {
            visualCosine > 0f && colorCosine > 0f ->
                (visualCosine * 0.62f) + (colorCosine * 0.24f) + (temporalBoost * 0.14f)
            visualCosine > 0f ->
                (visualCosine * 0.78f) + (temporalBoost * 0.22f)
            else ->
                (colorCosine * 0.68f) + (temporalBoost * 0.32f)
        }
        return blended.coerceIn(0f, 1f)
    }

    fun buildReasonLabel(visualCosine: Float, colorCosine: Float, timestampDeltaMs: Long): String {
        val absHours = abs(timestampDeltaMs) / 3_600_000f
        return when {
            absHours <= 14f && visualCosine >= 0.72f -> "Same-Day Outfit"
            colorCosine >= 0.80f -> "Palette & Lighting"
            visualCosine >= 0.75f -> "Visual Aesthetic"
            else -> "Similar Vibe"
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FindMatchingVibesSheet(
    anchorItem: ScreenshotItem,
    libraryItems: List<ScreenshotItem>,
    onSelectItem: (ScreenshotItem) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalAppColors.current
    val repository = remember(context) { MediaRepository.getInstance(context) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var isLoading by remember(anchorItem.id) { mutableStateOf(true) }
    var matches by remember(anchorItem.id) { mutableStateOf<List<MatchingVibeCandidate>>(emptyList()) }

    LaunchedEffect(anchorItem.id, libraryItems.size) {
        isLoading = true
        matches = withContext(Dispatchers.Default) {
            val pool = (libraryItems + repository.items.value).distinctBy { it.id }
            val candidates = pool.filter {
                it.id != anchorItem.id && !it.isVideo && !it.isRecycled && !it.isHidden
            }
            if (candidates.isEmpty()) return@withContext emptyList()

            val anchorEmbedding = repository.semanticEmbeddingDao.getEmbeddingForImage(anchorItem.id)?.toFloatArray()
            val allEmbeddings = if (anchorEmbedding != null) {
                repository.semanticEmbeddingDao.getAllEmbeddings(SemanticVisionEngine.EMBEDDING_DIM)
            } else {
                emptyMap()
            }

            val anchorColorHist = ImageEditorPipeline
                .decodeBoundedBitmap(context, anchorItem.uri, anchorItem.filePath, 192, anchorItem.id)
                ?.let { bmp ->
                    val hist = MatchingVibeScorer.computeDominantColorHistogram(bmp)
                    bmp.recycle()
                    hist
                }

            // Pre-rank candidates by visual embedding + timestamp proximity to keep color histogram decode fast
            val roughTop = candidates.sortedByDescending { cand ->
                val vis = if (anchorEmbedding != null) {
                    val vec = allEmbeddings[cand.id]
                    if (vec != null) SemanticVisionEngine.cosineSimilarity(anchorEmbedding, vec) else 0f
                } else 0f
                val dtHours = abs(cand.dateAdded - anchorItem.dateAdded) / 3_600_000f
                val temporal = (1f - (dtHours / 48f)).coerceIn(0f, 1f)
                vis * 0.75f + temporal * 0.25f
            }.take(42)

            roughTop.mapNotNull { cand ->
                val vis = if (anchorEmbedding != null) {
                    allEmbeddings[cand.id]?.let { SemanticVisionEngine.cosineSimilarity(anchorEmbedding, it) } ?: 0f
                } else 0f
                val candHist = ImageEditorPipeline
                    .decodeBoundedBitmap(context, cand.uri, cand.filePath, 160, cand.id)
                    ?.let { bmp ->
                        val h = MatchingVibeScorer.computeDominantColorHistogram(bmp)
                        bmp.recycle()
                        h
                    }
                val colorCos = if (anchorColorHist != null && candHist != null) {
                    MatchingVibeScorer.histogramCosine(anchorColorHist, candHist)
                } else 0f
                val deltaMs = cand.dateAdded - anchorItem.dateAdded
                val finalScore = MatchingVibeScorer.computeVibeMatchScore(vis, colorCos, deltaMs)
                if (finalScore < 0.38f) null
                else MatchingVibeCandidate(
                    item = cand,
                    score = finalScore,
                    matchLabel = MatchingVibeScorer.buildReasonLabel(vis, colorCos, deltaMs)
                )
            }.sortedByDescending { it.score }.take(24)
        }
        isLoading = false
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (colors.isDark) Color(0xF50B0D12) else Color(0xFCFFFFFF),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 640.dp)
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Similar Aesthetic & Outfit Vibes",
                            color = colors.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = "Visual composition • Dominant palette • Same-day boost",
                            color = colors.textSecondary,
                            fontSize = 11.5.sp
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = colors.textSecondary)
                }
            }

            when {
                isLoading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = Color(0xFF38BDF8), modifier = Modifier.size(30.dp))
                            Text("Matching outfit tones & lighting...", color = colors.textSecondary, fontSize = 12.sp)
                        }
                    }
                }
                matches.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 44.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No matching aesthetic or outfit photos found yet.",
                            color = colors.textSecondary,
                            fontSize = 13.sp
                        )
                    }
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(matches, key = { it.item.id }) { cand ->
                            Box(
                                modifier = Modifier
                                    .aspectRatio(0.85f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(colors.cardFill)
                                    .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                                    .clickable {
                                        onDismiss()
                                        onSelectItem(cand.item)
                                    }
                            ) {
                                AsyncImage(
                                    model = cand.item.uri,
                                    contentDescription = cand.item.filename,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xC8090B10))
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "${(cand.score * 100).roundToInt()}% • ${cand.matchLabel}",
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
