package com.example.photo.engine.player

import java.util.Locale
import kotlin.math.max

enum class VideoChapterSource {
    EMBEDDED,
    AI_GENERATED;

    companion object {
        fun fromRaw(raw: String?): VideoChapterSource =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: EMBEDDED
    }
}

/**
 * Single chapter marker inside a video timeline (from container atoms or on-device AI segmentation).
 */
data class VideoChapter(
    val index: Int,
    val title: String,
    val startMs: Long,
    val endMs: Long,
    val source: VideoChapterSource = VideoChapterSource.EMBEDDED,
    val thumbnailPath: String? = null
) {
    val durationMs: Long
        get() = (endMs - startMs).coerceAtLeast(0L)
}

/**
 * Pure chapter lookup, normalization, and formatting utilities (JVM unit-testable).
 */
object VideoChapterMath {

    fun normalizeChapters(
        rawChapters: List<VideoChapter>,
        durationMs: Long
    ): List<VideoChapter> {
        if (rawChapters.isEmpty()) return emptyList()
        val safeDuration = max(durationMs, rawChapters.maxOf { max(it.startMs, it.endMs) })
        val sorted = rawChapters
            .map { it.copy(startMs = it.startMs.coerceAtLeast(0L), title = it.title.trim().ifBlank { "Chapter ${it.index + 1}" }) }
            .sortedBy { it.startMs }

        val deduped = ArrayList<VideoChapter>(sorted.size)
        for (ch in sorted) {
            val prev = deduped.lastOrNull()
            if (prev != null && kotlin.math.abs(ch.startMs - prev.startMs) < 1_000L) {
                continue
            }
            deduped.add(ch)
        }
        if (deduped.isEmpty()) return emptyList()

        return deduped.mapIndexed { idx, ch ->
            val nextStart = deduped.getOrNull(idx + 1)?.startMs
            val computedEnd = when {
                nextStart != null && nextStart > ch.startMs -> nextStart
                ch.endMs > ch.startMs -> ch.endMs.coerceAtMost(safeDuration.coerceAtLeast(ch.startMs + 1L))
                safeDuration > ch.startMs -> safeDuration
                else -> ch.startMs + 1_000L
            }
            ch.copy(
                index = idx,
                endMs = computedEnd
            )
        }
    }

    fun findActiveChapterIndex(
        chapters: List<VideoChapter>,
        positionMs: Long
    ): Int {
        if (chapters.isEmpty()) return -1
        val pos = positionMs.coerceAtLeast(0L)
        for (i in chapters.indices.reversed()) {
            if (pos >= chapters[i].startMs) return i
        }
        return 0
    }

    fun findActiveChapter(
        chapters: List<VideoChapter>,
        positionMs: Long
    ): VideoChapter? {
        val idx = findActiveChapterIndex(chapters, positionMs)
        return chapters.getOrNull(idx)
    }

    fun formatChapterTimestamp(ms: Long): String {
        val totalSec = (ms.coerceAtLeast(0L) / 1_000L)
        val hours = totalSec / 3_600L
        val minutes = (totalSec % 3_600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }
}
