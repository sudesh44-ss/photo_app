package com.example.photo.engine.player

import android.net.Uri
import com.example.photo.engine.db.dao.VideoSkipSegmentDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Feature 1 (Part A - Batch 3): On-Device Sponsor / Ad-Read Segment Detector.
 *
 * Scans cached `SubtitleCue` transcripts and chapter transitions for promotional/sponsor reads
 * (`"sponsored by"`, `"promo code"`, `"use my link"`, `"check out the description"`,
 * `"discount code"`, `"partnered with"`, `"link in bio"`) and persists `SkipSegmentType.SPONSOR`
 * into `video_skip_segments` SQLite cache.
 */
object SponsorSegmentDetector {

    private val SPONSOR_TRIGGER_PHRASES = listOf(
        "sponsored by",
        "today's sponsor",
        "this video is sponsored",
        "promo code",
        "discount code",
        "coupon code",
        "use my link",
        "use code",
        "check out the description",
        "link in the description",
        "link in bio",
        "partnered with",
        "thank you to our sponsor"
    )

    private val SPONSOR_CHAPTER_KEYWORDS = listOf(
        "sponsor", "ad read", "ad-read", "promotion", "promo", "brought to you by"
    )

    fun isSponsorUtterance(text: String): Boolean {
        val lower = text.lowercase()
        return SPONSOR_TRIGGER_PHRASES.any { lower.contains(it) }
    }

    fun detectSponsorSegments(
        cues: List<SubtitleCue>,
        chapters: List<VideoChapter> = emptyList(),
        durationMs: Long = 0L
    ): List<VideoSkipSegment> {
        val out = mutableListOf<VideoSkipSegment>()

        // 1. Chapter title sponsor detection
        for (ch in chapters) {
            val lowerTitle = ch.title.lowercase()
            if (SPONSOR_CHAPTER_KEYWORDS.any { lowerTitle.contains(it) }) {
                val endMs = if (ch.endMs > ch.startMs) ch.endMs else durationMs
                if (endMs - ch.startMs >= 5_000L) {
                    out += VideoSkipSegment(
                        type = SkipSegmentType.SPONSOR,
                        startMs = ch.startMs,
                        endMs = endMs,
                        confidence = 0.94f,
                        source = "CHAPTER_SPONSOR"
                    )
                }
            }
        }

        // 2. Transcript cue cluster detection (expands matched anchor cue +/- adjacent sponsor pitch cues)
        if (cues.isNotEmpty()) {
            val sorted = cues.sortedBy { it.startMs }
            var i = 0
            while (i < sorted.size) {
                val cue = sorted[i]
                if (isSponsorUtterance(cue.originalText)) {
                    var segStart = cue.startMs
                    var segEnd = cue.endMs
                    var j = i + 1
                    // Extend forward while cues remain within 6s gap and stay under 75s ad read window
                    while (j < sorted.size) {
                        val next = sorted[j]
                        val gap = next.startMs - segEnd
                        if (gap > 6_000L || (next.endMs - segStart) > 75_000L) break
                        val lower = next.originalText.lowercase()
                        val continuesPitch = isSponsorUtterance(next.originalText) ||
                            lower.contains("% off") || lower.contains("percent off") ||
                            lower.contains("free trial") || lower.contains("sign up") ||
                            lower.contains("visit ") || lower.contains(".com") ||
                            (j - i) <= 4
                        if (!continuesPitch) break
                        segEnd = maxOf(segEnd, next.endMs)
                        j++
                    }
                    // Include minimum practical skip span (>= 8s)
                    if (segEnd - segStart < 8_000L) {
                        val clampedEnd = (segStart + 20_000L).let {
                            if (durationMs > 0L) minOf(it, durationMs) else it
                        }
                        segEnd = maxOf(segEnd, clampedEnd)
                    }
                    val overlapsChapter = out.any {
                        segStart < it.endMs && segEnd > it.startMs
                    }
                    if (!overlapsChapter && segEnd > segStart) {
                        out += VideoSkipSegment(
                            type = SkipSegmentType.SPONSOR,
                            startMs = segStart,
                            endMs = segEnd,
                            confidence = 0.89f,
                            source = "TRANSCRIPT_SPONSOR_NLP"
                        )
                    }
                    i = j
                } else {
                    i++
                }
            }
        }
        return out
    }

    suspend fun detectAndMergeWithExisting(
        dao: VideoSkipSegmentDao?,
        videoUri: Uri,
        durationMs: Long,
        cues: List<SubtitleCue>,
        chapters: List<VideoChapter>
    ): List<VideoSkipSegment> = withContext(Dispatchers.IO) {
        val sponsors = detectSponsorSegments(cues, chapters, durationMs)
        if (sponsors.isEmpty()) return@withContext emptyList()
        val mediaKey = SmartSegmentDetector.buildMediaKey(videoUri, durationMs)
        val existing = dao?.getSegmentsForVideo(mediaKey).orEmpty()
        val merged = (existing.filter { it.type != SkipSegmentType.SPONSOR } + sponsors)
            .sortedBy { it.startMs }
        dao?.saveSegmentsForVideo(mediaKey, merged)
        sponsors
    }
}
