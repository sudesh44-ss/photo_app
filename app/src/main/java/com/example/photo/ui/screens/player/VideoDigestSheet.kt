package com.example.photo.ui.screens.player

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.photo.data.VideoMediaItem
import com.example.photo.engine.player.SubtitleCue
import com.example.photo.engine.player.VideoChapter
import kotlin.math.ln
import kotlin.math.sqrt

data class DigestTakeawayBullet(
    val timestampMs: Long,
    val formattedTimestamp: String,
    val summaryText: String,
    val importanceScore: Float
)

/**
 * On-Device TF-IDF + TextRank Extractive Video Summarizer generating 3-5 crisp timestamped
 * takeaway bullets over cached `Whisper` transcripts (with chapter fallback when no captions exist).
 */
object VideoDigestSummarizer {

    private val STOP_WORDS = setOf(
        "the", "and", "that", "have", "for", "not", "with", "you", "this", "but", "his",
        "from", "they", "say", "her", "she", "will", "one", "all", "would", "there", "their",
        "what", "out", "about", "who", "get", "which", "when", "make", "can", "like", "just",
        "know", "take", "into", "your", "some", "could", "them", "see", "other", "than", "then",
        "now", "look", "only", "come", "its", "over", "also", "back", "after", "use", "how",
        "our", "well", "way", "even", "new", "want", "because", "any", "these", "give", "most",
        "are", "was", "were", "been", "has", "had", "did", "does", "doing", "very", "here"
    )

    fun extractKeyTakeaways(
        cues: List<SubtitleCue>,
        chapters: List<VideoChapter> = emptyList(),
        maxBullets: Int = 5
    ): List<DigestTakeawayBullet> {
        val cleanCues = cues
            .map { it.copy(originalText = it.originalText.replace(Regex("\\s+"), " ").trim()) }
            .filter { it.originalText.length >= 16 }

        if (cleanCues.isEmpty()) {
            return chapters.take(maxBullets).map { ch ->
                DigestTakeawayBullet(
                    timestampMs = ch.startMs,
                    formattedTimestamp = VideoMediaItem.formatDuration(ch.startMs),
                    summaryText = ch.title,
                    importanceScore = 1f
                )
            }
        }

        // Tokenize each cue for TF-IDF + TextRank similarity graph
        val tokenized = cleanCues.map { cue ->
            cue.originalText.lowercase()
                .split(Regex("[^a-z0-9\\u0900-\\u097F]+"))
                .filter { it.length >= 3 && it !in STOP_WORDS }
        }

        val df = HashMap<String, Int>()
        tokenized.forEach { tokens ->
            tokens.distinct().forEach { tok -> df[tok] = (df[tok] ?: 0) + 1 }
        }
        val nDocs = cleanCues.size.toFloat().coerceAtLeast(1f)
        val tfidfVectors = tokenized.map { tokens ->
            val tf = tokens.groupingBy { it }.eachCount()
            val vec = HashMap<String, Float>()
            var normSq = 0f
            tf.forEach { (term, count) ->
                val idf = ln((nDocs + 1f) / ((df[term] ?: 1) + 0.5f)) + 1f
                val w = count * idf
                vec[term] = w
                normSq += w * w
            }
            val norm = sqrt(normSq).coerceAtLeast(1e-4f)
            vec.mapValues { (_, v) -> v / norm }
        }

        // TextRank centrality score across cue similarity graph
        val centrality = FloatArray(cleanCues.size) { 1f }
        for (i in cleanCues.indices) {
            var sumSim = 0f
            for (j in cleanCues.indices) {
                if (i == j) continue
                sumSim += sparseCosine(tfidfVectors[i], tfidfVectors[j])
            }
            val cueWeight = (cleanCues[i].originalText.length.coerceAtMost(140) / 140f) * 0.4f
            centrality[i] = sumSim + cueWeight
        }

        // Select top non-redundant bullets separated by at least 12s (or index separation on short clips)
        val rankedIndices = cleanCues.indices.sortedByDescending { centrality[it] }
        val targetCount = maxBullets.coerceIn(3, 5).coerceAtMost(cleanCues.size)
        val pickedIndices = mutableListOf<Int>()
        for (idx in rankedIndices) {
            if (pickedIndices.size >= targetCount) break
            val ts = cleanCues[idx].startMs
            val tooClose = pickedIndices.any { kotlin.math.abs(cleanCues[it].startMs - ts) < 12_000L }
            val tooSimilar = pickedIndices.any { sparseCosine(tfidfVectors[it], tfidfVectors[idx]) > 0.65f }
            if (!tooClose && !tooSimilar) {
                pickedIndices += idx
            }
        }
        if (pickedIndices.size < minOf(3, cleanCues.size)) {
            for (idx in rankedIndices) {
                if (pickedIndices.size >= minOf(targetCount, cleanCues.size)) break
                if (idx !in pickedIndices) pickedIndices += idx
            }
        }

        return pickedIndices.sorted().map { idx ->
            val cue = cleanCues[idx]
            DigestTakeawayBullet(
                timestampMs = cue.startMs,
                formattedTimestamp = VideoMediaItem.formatDuration(cue.startMs),
                summaryText = cue.originalText,
                importanceScore = centrality[idx]
            )
        }
    }

    private fun sparseCosine(a: Map<String, Float>, b: Map<String, Float>): Float {
        if (a.isEmpty() || b.isEmpty()) return 0f
        var dot = 0f
        val (small, large) = if (a.size <= b.size) a to b else b to a
        small.forEach { (k, va) ->
            large[k]?.let { vb -> dot += va * vb }
        }
        return dot
    }
}

/**
 * Interactive `3-Bullet Quick Digest` Bottom Sheet surfacing timestamped extractive takeaways
 * that seek playback directly on tap.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoDigestSheet(
    cues: List<SubtitleCue>,
    chapters: List<VideoChapter>,
    onJumpToTimestamp: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val bullets = remember(cues, chapters) {
        VideoDigestSummarizer.extractKeyTakeaways(cues = cues, chapters = chapters, maxBullets = 5)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xF5101116),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        text = "Quick Digest Summary",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Text(
                        text = "On-device TF-IDF / TextRank key takeaways • Tap timestamp to jump",
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 11.sp
                        )
                    )
                }
            }

            if (bullets.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(16.dp)
                ) {
                    Text(
                        text = "Generate Auto-Captions or load a subtitle track in Audio & Subtitles to produce a timestamped Quick Digest.",
                        style = MaterialTheme.typography.bodySmall.copy(color = Color.White.copy(alpha = 0.78f))
                    )
                }
            } else {
                bullets.forEach { bullet ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0x16FFFFFF))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
                            .clickable {
                                onJumpToTimestamp(bullet.timestampMs)
                                onDismiss()
                            }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF38BDF8).copy(alpha = 0.22f))
                                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.6f), CircleShape)
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = bullet.formattedTimestamp,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = Color(0xFFBAE6FD),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp
                                )
                            )
                        }
                        Text(
                            text = bullet.summaryText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = Color.White.copy(alpha = 0.92f),
                                lineHeight = 18.sp
                            ),
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
