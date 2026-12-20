package com.example.photo.engine.player

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.media3.common.Tracks
import androidx.media3.extractor.metadata.id3.ChapterFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import com.example.photo.engine.db.dao.VideoChapterDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Dual-Source Video Chapter Resolver & Thumbnail Cache:
 * - Tier 1: Embedded container chapter atoms (`.mp4`/`.m4v` Nero `chpl`, `.mkv`/`.webm` EBML `Chapters`,
 *   or Media3 ID3 `ChapterFrame` metadata).
 * - Tier 2: On-device AI Auto-Chapters combining cached transcript pause/topic boundaries with visual
 *   histogram scene-change detection for videos `>= 3 minutes`, persisted to `video_chapters`.
 */
class VideoChapterRepository(
    context: Context,
    private val chapterDao: VideoChapterDao
) {
    private val appContext = context.applicationContext ?: context

    suspend fun loadChapters(
        videoUri: Uri,
        filePath: String = "",
        durationMs: Long = 0L,
        tracks: Tracks? = null
    ): List<VideoChapter> = withContext(Dispatchers.IO) {
        val uriKey = videoUri.toString()
        val cached = chapterDao.getChaptersForVideo(uriKey)
        if (cached.isNotEmpty()) {
            return@withContext VideoChapterMath.normalizeChapters(cached, durationMs)
        }

        val embedded = extractEmbeddedChapters(
            videoUri = videoUri,
            filePath = filePath,
            durationMs = durationMs,
            tracks = tracks
        )
        if (embedded.isNotEmpty()) {
            chapterDao.saveChaptersForVideo(uriKey, embedded)
            return@withContext embedded
        }
        emptyList()
    }

    suspend fun extractEmbeddedChapters(
        videoUri: Uri,
        filePath: String = "",
        durationMs: Long = 0L,
        tracks: Tracks? = null
    ): List<VideoChapter> = withContext(Dispatchers.IO) {
        val containerChapters = parseEmbeddedChaptersFromSource(videoUri, filePath, durationMs)
        if (containerChapters.isNotEmpty()) return@withContext containerChapters

        if (tracks != null) {
            val id3Chapters = extractFromMedia3Tracks(tracks, durationMs)
            if (id3Chapters.isNotEmpty()) return@withContext id3Chapters
        }
        emptyList()
    }

    suspend fun generateAutoChapters(
        videoUri: Uri,
        filePath: String = "",
        durationMs: Long,
        cachedTranscriptCues: List<SubtitleCue> = emptyList()
    ): List<VideoChapter> = withContext(Dispatchers.IO) {
        if (!canGenerateAutoChapters(durationMs)) return@withContext emptyList()

        val uriKey = videoUri.toString()
        val existing = chapterDao.getChaptersForVideo(uriKey)
        if (existing.isNotEmpty()) {
            return@withContext VideoChapterMath.normalizeChapters(existing, durationMs)
        }

        val transcriptCues = if (cachedTranscriptCues.isNotEmpty()) {
            cachedTranscriptCues
        } else {
            loadAnyCachedTranscriptCues(videoUri)
        }

        val sceneTimestamps = detectVisualSceneBoundaries(
            videoUri = videoUri,
            filePath = filePath,
            durationMs = durationMs
        )

        val generated = buildAutoChaptersFromSignals(
            durationMs = durationMs,
            transcriptCues = transcriptCues,
            sceneTimestampsMs = sceneTimestamps
        )
        if (generated.isNotEmpty()) {
            chapterDao.saveChaptersForVideo(uriKey, generated)
        }
        generated
    }

    suspend fun loadOrExtractChapterThumbnail(
        videoUri: Uri,
        filePath: String,
        chapter: VideoChapter,
        durationMs: Long
    ): String? = withContext(Dispatchers.IO) {
        val existingPath = chapter.thumbnailPath
        if (!existingPath.isNullOrBlank() && File(existingPath).let { it.exists() && it.length() > 0L }) {
            return@withContext existingPath
        }

        val thumbFile = File(chapterThumbDir(videoUri.toString(), durationMs), "${chapter.index}.webp")
        if (thumbFile.exists() && thumbFile.length() > 0L) {
            chapterDao.updateChapterThumbnail(videoUri.toString(), chapter.index, thumbFile.absolutePath)
            return@withContext thumbFile.absolutePath
        }

        val sampleMs = (chapter.startMs + 1_500L).coerceIn(
            0L,
            max(0L, if (durationMs > 200L) durationMs - 200L else chapter.startMs)
        )
        val retriever = MediaMetadataRetriever()
        try {
            val ready = runCatching {
                if (filePath.isNotBlank() && File(filePath).exists()) {
                    retriever.setDataSource(filePath)
                } else {
                    retriever.setDataSource(appContext, videoUri)
                }
                true
            }.getOrDefault(false)
            if (!ready) return@withContext null

            val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                runCatching {
                    retriever.getScaledFrameAtTime(
                        sampleMs * 1_000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        CHAPTER_THUMB_WIDTH_PX,
                        CHAPTER_THUMB_HEIGHT_PX
                    )
                }.getOrNull()
            } else {
                null
            } ?: runCatching {
                retriever.getFrameAtTime(sampleMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }.getOrNull()?.let { raw ->
                val scaled = Bitmap.createScaledBitmap(raw, CHAPTER_THUMB_WIDTH_PX, CHAPTER_THUMB_HEIGHT_PX, true)
                if (scaled !== raw && !raw.isRecycled) raw.recycle()
                scaled
            } ?: return@withContext null

            try {
                FileOutputStream(thumbFile).use { out ->
                    val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        Bitmap.CompressFormat.WEBP_LOSSY
                    } else {
                        @Suppress("DEPRECATION")
                        Bitmap.CompressFormat.WEBP
                    }
                    frame.compress(format, 78, out)
                }
            } finally {
                if (!frame.isRecycled) frame.recycle()
            }

            if (thumbFile.exists() && thumbFile.length() > 0L) {
                chapterDao.updateChapterThumbnail(videoUri.toString(), chapter.index, thumbFile.absolutePath)
                thumbFile.absolutePath
            } else {
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun parseEmbeddedChaptersFromSource(
        videoUri: Uri,
        filePath: String,
        durationMs: Long
    ): List<VideoChapter> {
        // 1. Direct local file path if readable
        if (filePath.isNotBlank()) {
            val f = File(filePath)
            if (f.exists() && f.canRead()) {
                runCatching {
                    FileInputStream(f).use { fis ->
                        val parsed = parseContainerChaptersFromChannel(fis.channel, f.length(), durationMs)
                        if (parsed.isNotEmpty()) return parsed
                    }
                }
            }
        }

        // 2. Scoped storage ParcelFileDescriptor via ContentResolver
        var pfd: ParcelFileDescriptor? = null
        try {
            pfd = appContext.contentResolver.openFileDescriptor(videoUri, "r") ?: return emptyList()
            FileInputStream(pfd.fileDescriptor).use { fis ->
                val totalLen = fis.channel.size()
                return parseContainerChaptersFromChannel(fis.channel, totalLen, durationMs)
            }
        } catch (_: Throwable) {
            return emptyList()
        } finally {
            runCatching { pfd?.close() }
        }
    }

    private fun loadAnyCachedTranscriptCues(videoUri: Uri): List<SubtitleCue> {
        val mediaKey = videoUri.toString()
        val candidateCodes = listOf("en", "hi", "ja", "es", "fr", "de", "ko", "ta", "te")
        for (code in candidateCodes) {
            val f = SubtitleCueUtils.computeSubtitleCacheFile(
                cacheDir = appContext.cacheDir,
                mediaKey = mediaKey,
                suffix = "captions_$code"
            )
            if (f.exists() && f.length() > 16L) {
                val cues = runCatching { SubtitleCueUtils.parseSrtOrVttCues(f.readText()) }.getOrNull()
                if (!cues.isNullOrEmpty()) return cues
            }
        }
        return emptyList()
    }

    private fun detectVisualSceneBoundaries(
        videoUri: Uri,
        filePath: String,
        durationMs: Long
    ): List<Long> {
        if (durationMs < MIN_AUTO_CHAPTER_DURATION_MS) return emptyList()
        val retriever = MediaMetadataRetriever()
        try {
            val ready = runCatching {
                if (filePath.isNotBlank() && File(filePath).exists()) {
                    retriever.setDataSource(filePath)
                } else {
                    retriever.setDataSource(appContext, videoUri)
                }
                true
            }.getOrDefault(false)
            if (!ready) return emptyList()

            val sampleCount = 18
            val stepMs = (durationMs / sampleCount).coerceAtLeast(10_000L)
            val timestamps = ArrayList<Long>(sampleCount)
            val histograms = ArrayList<FloatArray>(sampleCount)

            var t = 0L
            while (t < durationMs - 2_000L && timestamps.size < sampleCount) {
                val bmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    runCatching {
                        retriever.getScaledFrameAtTime(
                            t * 1_000L,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            96,
                            54
                        )
                    }.getOrNull()
                } else {
                    runCatching {
                        retriever.getFrameAtTime(t * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    }.getOrNull()
                }
                if (bmp != null) {
                    try {
                        timestamps.add(t)
                        histograms.add(computeLumaHistogram16(bmp))
                    } finally {
                        if (!bmp.isRecycled) bmp.recycle()
                    }
                }
                t += stepMs
            }

            return selectSceneCutTimestamps(timestamps, histograms, minGapMs = 25_000L)
        } catch (_: Throwable) {
            return emptyList()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun chapterThumbDir(videoUri: String, durationMs: Long): File {
        val hash = sha256Short("${videoUri}_${durationMs}")
        return File(appContext.cacheDir, "video_chapter_thumbs/$hash").apply {
            if (!exists()) mkdirs()
        }
    }

    companion object {
        const val MIN_AUTO_CHAPTER_DURATION_MS = 180_000L // 3 minutes
        private const val CHAPTER_THUMB_WIDTH_PX = 224
        private const val CHAPTER_THUMB_HEIGHT_PX = 126
        private const val MAX_CHAPTER_ATOM_BYTES = 512 * 1024

        fun canGenerateAutoChapters(durationMs: Long): Boolean =
            durationMs >= MIN_AUTO_CHAPTER_DURATION_MS

        fun extractFromMedia3Tracks(tracks: Tracks, durationMs: Long): List<VideoChapter> {
            val found = mutableListOf<VideoChapter>()
            for (group in tracks.groups) {
                for (i in 0 until group.length) {
                    val meta = group.getTrackFormat(i).metadata ?: continue
                    for (m in 0 until meta.length()) {
                        val entry = meta[m]
                        if (entry is ChapterFrame) {
                            var title = ""
                            for (s in 0 until entry.subFrameCount) {
                                val sub = entry.getSubFrame(s)
                                if (sub is TextInformationFrame && sub.values.isNotEmpty()) {
                                    title = sub.values.first()
                                    break
                                }
                            }
                            found += VideoChapter(
                                index = found.size,
                                title = title.ifBlank { entry.chapterId }.ifBlank { "Chapter ${found.size + 1}" },
                                startMs = entry.startTimeMs.toLong().coerceAtLeast(0L),
                                endMs = entry.endTimeMs.toLong().coerceAtLeast(entry.startTimeMs.toLong()),
                                source = VideoChapterSource.EMBEDDED
                            )
                        }
                    }
                }
            }
            return VideoChapterMath.normalizeChapters(found, durationMs)
        }

        fun parseContainerChaptersFromChannel(
            channel: FileChannel,
            totalLen: Long,
            durationMs: Long
        ): List<VideoChapter> {
            if (totalLen < 12L) return emptyList()
            channel.position(0L)
            val head = ByteArray(12)
            if (readFully(channel, head) < 12) return emptyList()

            // EBML Magic Header: 0x1A 0x45 0xDF 0xA3 (MKV / WebM)
            if ((head[0].toInt() and 0xFF) == 0x1A &&
                (head[1].toInt() and 0xFF) == 0x45 &&
                (head[2].toInt() and 0xFF) == 0xDF &&
                (head[3].toInt() and 0xFF) == 0xA3
            ) {
                return parseMatroskaChaptersFromChannel(channel, totalLen, durationMs)
            }

            // ISO Base Media File Format (`ftyp`, `moov`, `mdat`...) -> search moov/udta/chpl
            return parseMp4ChaptersFromChannel(channel, 0L, totalLen, durationMs)
        }

        private fun parseMp4ChaptersFromChannel(
            channel: FileChannel,
            startOffset: Long,
            endOffset: Long,
            durationMs: Long
        ): List<VideoChapter> {
            var pos = startOffset
            val headerBuf = ByteBuffer.allocate(16)
            while (pos + 8L <= endOffset) {
                channel.position(pos)
                headerBuf.clear()
                headerBuf.limit(8)
                if (channel.read(headerBuf) < 8) break
                headerBuf.flip()

                val rawSize = headerBuf.int.toLong() and 0xFFFFFFFFL
                val typeBytes = ByteArray(4)
                headerBuf.get(typeBytes)
                val boxType = String(typeBytes, Charsets.US_ASCII)

                var headerSize = 8L
                val boxSize = when (rawSize) {
                    0L -> endOffset - pos
                    1L -> {
                        if (pos + 16L > endOffset) break
                        headerBuf.clear()
                        headerBuf.limit(8)
                        if (channel.read(headerBuf) < 8) break
                        headerBuf.flip()
                        headerSize = 16L
                        headerBuf.long
                    }
                    else -> rawSize
                }
                if (boxSize < headerSize || pos + boxSize > endOffset) break
                val childStart = pos + headerSize
                val childEnd = pos + boxSize

                when (boxType) {
                    "moov", "udta" -> {
                        val nested = parseMp4ChaptersFromChannel(channel, childStart, childEnd, durationMs)
                        if (nested.isNotEmpty()) return nested
                    }
                    "chpl" -> {
                        val payloadLen = (childEnd - childStart).toInt()
                        if (payloadLen in 6..MAX_CHAPTER_ATOM_BYTES) {
                            channel.position(childStart)
                            val payload = ByteArray(payloadLen)
                            if (readFully(channel, payload) == payloadLen) {
                                val parsed = parseMp4ChplPayload(payload, durationMs)
                                if (parsed.isNotEmpty()) return parsed
                            }
                        }
                    }
                }
                pos = childEnd
            }
            return emptyList()
        }

        /**
         * Parses an ISO-BMFF Nero `chpl` atom payload into normalized [VideoChapter]s.
         */
        fun parseMp4ChplPayload(
            payload: ByteArray,
            durationMs: Long
        ): List<VideoChapter> {
            if (payload.size < 6) return emptyList()
            val buf = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN)
            val version = buf.get().toInt() and 0xFF
            buf.position(4) // skip version(1) + flags(3)
            val count = if (version >= 1) {
                if (buf.remaining() < 5) return emptyList()
                buf.get() // reserved byte
                buf.int.coerceIn(0, 500)
            } else {
                if (buf.remaining() < 1) return emptyList()
                buf.get().toInt() and 0xFF
            }
            val chapters = ArrayList<VideoChapter>(count)
            for (i in 0 until count) {
                if (buf.remaining() < 9) break
                val start100Ns = buf.long
                val titleLen = buf.get().toInt() and 0xFF
                if (buf.remaining() < titleLen) break
                val titleBytes = ByteArray(titleLen)
                buf.get(titleBytes)
                val title = String(titleBytes, Charsets.UTF_8).trim()
                val startMs = (start100Ns.coerceAtLeast(0L)) / 10_000L
                chapters += VideoChapter(
                    index = i,
                    title = title.ifBlank { "Chapter ${i + 1}" },
                    startMs = startMs,
                    endMs = startMs,
                    source = VideoChapterSource.EMBEDDED
                )
            }
            return VideoChapterMath.normalizeChapters(chapters, durationMs)
        }

        private fun parseMatroskaChaptersFromChannel(
            channel: FileChannel,
            totalLen: Long,
            durationMs: Long
        ): List<VideoChapter> {
            channel.position(0L)
            var pos = 0L
            while (pos + 4L < totalLen) {
                val idPair = readEbmlIdAt(channel, pos, totalLen) ?: break
                val sizePair = readEbmlSizeAt(channel, idPair.second, totalLen) ?: break
                val dataStart = sizePair.second
                val elemSize = sizePair.first
                val elemEnd = if (elemSize < 0L) totalLen else (dataStart + elemSize).coerceAtMost(totalLen)

                when (idPair.first) {
                    0x18538067L -> { // Segment: walk children
                        pos = dataStart
                        continue
                    }
                    0x1043A770L -> { // Chapters!
                        val len = (elemEnd - dataStart).toInt()
                        if (len in 4..MAX_CHAPTER_ATOM_BYTES) {
                            channel.position(dataStart)
                            val bytes = ByteArray(len)
                            if (readFully(channel, bytes) == len) {
                                return parseMatroskaChaptersBytes(bytes, durationMs)
                            }
                        }
                        return emptyList()
                    }
                }
                if (elemEnd <= pos) break
                pos = elemEnd
            }
            return emptyList()
        }

        /**
         * Parses the payload of a Matroska/WebM EBML `Chapters` (`0x1043A770`) element.
         */
        fun parseMatroskaChaptersBytes(
            bytes: ByteArray,
            durationMs: Long
        ): List<VideoChapter> {
            val found = mutableListOf<VideoChapter>()

            fun walk(start: Int, end: Int, inAtom: Boolean, curStartMs: LongArray, curEndMs: LongArray, curTitle: Array<String?>) {
                var pos = start
                while (pos < end) {
                    val idRes = readEbmlVintId(bytes, pos, end) ?: break
                    val sizeRes = readEbmlVintSize(bytes, idRes.second, end) ?: break
                    val dataStart = sizeRes.second
                    val rawDataSize = sizeRes.first
                    val elemEnd = if (rawDataSize < 0L) end else (dataStart.toLong() + rawDataSize).coerceAtMost(end.toLong()).toInt()
                    val dataSize = (elemEnd - dataStart).coerceAtLeast(0)

                    when (idRes.first) {
                        0x45B9L -> walk(dataStart, elemEnd, false, curStartMs, curEndMs, curTitle) // EditionEntry
                        0xB6L -> { // ChapterAtom
                            val startHolder = longArrayOf(-1L)
                            val endHolder = longArrayOf(-1L)
                            val titleHolder = arrayOf<String?>(null)
                            walk(dataStart, elemEnd, true, startHolder, endHolder, titleHolder)
                            if (startHolder[0] >= 0L) {
                                found += VideoChapter(
                                    index = found.size,
                                    title = titleHolder[0]?.takeIf { it.isNotBlank() } ?: "Chapter ${found.size + 1}",
                                    startMs = startHolder[0],
                                    endMs = if (endHolder[0] > startHolder[0]) endHolder[0] else startHolder[0],
                                    source = VideoChapterSource.EMBEDDED
                                )
                            }
                        }
                        0x80L -> if (inAtom) walk(dataStart, elemEnd, true, curStartMs, curEndMs, curTitle) // ChapterDisplay
                        0x91L -> if (inAtom && dataSize in 1..8) { // ChapterTimeStart (ns)
                            curStartMs[0] = readBigEndianUnsigned(bytes, dataStart, dataSize) / 1_000_000L
                        }
                        0x92L -> if (inAtom && dataSize in 1..8) { // ChapterTimeEnd (ns)
                            curEndMs[0] = readBigEndianUnsigned(bytes, dataStart, dataSize) / 1_000_000L
                        }
                        0x85L -> if (inAtom && dataSize in 1..512 && curTitle[0] == null) { // ChapString
                            curTitle[0] = String(bytes, dataStart, elemEnd - dataStart, Charsets.UTF_8).trim()
                        }
                    }
                    if (elemEnd <= pos) break
                    pos = elemEnd
                }
            }

            walk(0, bytes.size, false, longArrayOf(-1L), longArrayOf(-1L), arrayOf(null))
            return VideoChapterMath.normalizeChapters(found, durationMs)
        }

        fun buildAutoChaptersFromSignals(
            durationMs: Long,
            transcriptCues: List<SubtitleCue> = emptyList(),
            sceneTimestampsMs: List<Long> = emptyList()
        ): List<VideoChapter> {
            if (!canGenerateAutoChapters(durationMs)) return emptyList()

            val minGapMs = (durationMs / 10L).coerceIn(25_000L, 120_000L)
            val candidateStarts = sortedSetOf(0L)

            // 1. Transcript pause/topic boundaries (>= 3s silence gap)
            for (i in 1 until transcriptCues.size) {
                val gap = transcriptCues[i].startMs - transcriptCues[i - 1].endMs
                if (gap >= 3_000L) {
                    candidateStarts.add(transcriptCues[i].startMs.coerceIn(0L, durationMs - 10_000L))
                }
            }

            // 2. Visual histogram scene cuts
            for (ts in sceneTimestampsMs) {
                if (ts in 15_000L..(durationMs - 15_000L)) {
                    candidateStarts.add(ts)
                }
            }

            // 3. Filter spacing & ensure at least 4 chapters on >= 3 min videos
            val selected = mutableListOf(0L)
            for (ts in candidateStarts) {
                if (ts - selected.last() >= minGapMs && (durationMs - ts) >= 15_000L) {
                    selected.add(ts)
                }
                if (selected.size >= 10) break
            }

            if (selected.size < 4) {
                val targetSegments = when {
                    durationMs >= 20 * 60_000L -> 8
                    durationMs >= 8 * 60_000L -> 6
                    else -> 4
                }
                val interval = durationMs / targetSegments
                selected.clear()
                for (i in 0 until targetSegments) {
                    selected.add(i * interval)
                }
            }

            val raw = selected.mapIndexed { idx, startMs ->
                val endMs = selected.getOrNull(idx + 1) ?: durationMs
                val title = deriveChapterTitle(
                    chapterIndex = idx,
                    startMs = startMs,
                    endMs = endMs,
                    transcriptCues = transcriptCues
                )
                VideoChapter(
                    index = idx,
                    title = title,
                    startMs = startMs,
                    endMs = endMs,
                    source = VideoChapterSource.AI_GENERATED
                )
            }
            return VideoChapterMath.normalizeChapters(raw, durationMs)
        }

        private fun deriveChapterTitle(
            chapterIndex: Int,
            startMs: Long,
            endMs: Long,
            transcriptCues: List<SubtitleCue>
        ): String {
            val matchingCue = transcriptCues.firstOrNull { cue ->
                cue.startMs >= startMs && cue.startMs < endMs && cue.originalText.trim().length >= 6
            }
            if (matchingCue != null) {
                val words = matchingCue.originalText
                    .replace(Regex("[\\r\\n]+"), " ")
                    .replace(Regex("[^\\p{L}\\p{N}\\s'-]"), "")
                    .trim()
                    .split(Regex("\\s+"))
                    .filter { it.isNotBlank() }
                    .take(5)
                if (words.size >= 2) {
                    val snippet = words.joinToString(" ")
                        .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                    return if (words.size == 5) "$snippet..." else snippet
                }
            }
            if (chapterIndex == 0) return "Opening & Intro"
            return "Section ${chapterIndex + 1} (${VideoChapterMath.formatChapterTimestamp(startMs)})"
        }

        fun selectSceneCutTimestamps(
            timestampsMs: List<Long>,
            histograms: List<FloatArray>,
            minGapMs: Long = 25_000L,
            diffThreshold: Float = 0.42f
        ): List<Long> {
            if (timestampsMs.size != histograms.size || timestampsMs.size < 2) return emptyList()
            val cuts = mutableListOf<Long>()
            var lastCut = 0L
            for (i in 1 until histograms.size) {
                val l1 = histogramL1Distance(histograms[i - 1], histograms[i])
                val ts = timestampsMs[i]
                if (l1 >= diffThreshold && (ts - lastCut) >= minGapMs) {
                    cuts.add(ts)
                    lastCut = ts
                }
            }
            return cuts
        }

        private fun histogramL1Distance(a: FloatArray, b: FloatArray): Float {
            val n = min(a.size, b.size)
            var sum = 0f
            for (i in 0 until n) sum += abs(a[i] - b[i])
            return sum
        }

        private fun computeLumaHistogram16(bmp: Bitmap): FloatArray {
            val w = bmp.width
            val h = bmp.height
            val pixels = IntArray(w * h)
            bmp.getPixels(pixels, 0, w, 0, 0, w, h)
            val bins = FloatArray(16)
            for (px in pixels) {
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val luma = (0.299f * r + 0.587f * g + 0.114f * b).roundToInt().coerceIn(0, 255)
                bins[(luma ushr 4).coerceIn(0, 15)] += 1f
            }
            val total = pixels.size.coerceAtLeast(1).toFloat()
            for (i in bins.indices) bins[i] /= total
            return bins
        }

        private fun readFully(channel: FileChannel, dest: ByteArray): Int {
            val buf = ByteBuffer.wrap(dest)
            var total = 0
            while (buf.hasRemaining()) {
                val n = channel.read(buf)
                if (n < 0) break
                total += n
            }
            return total
        }

        private fun readEbmlIdAt(channel: FileChannel, pos: Long, limit: Long): Pair<Long, Long>? {
            if (pos >= limit) return null
            channel.position(pos)
            val tmp = ByteArray(min(4L, limit - pos).toInt())
            if (readFully(channel, tmp) < 1) return null
            return readEbmlVintId(tmp, 0, tmp.size)?.let { (id, nextRel) -> id to (pos + nextRel) }
        }

        private fun readEbmlSizeAt(channel: FileChannel, pos: Long, limit: Long): Pair<Long, Long>? {
            if (pos >= limit) return null
            channel.position(pos)
            val tmp = ByteArray(min(8L, limit - pos).toInt())
            if (readFully(channel, tmp) < 1) return null
            return readEbmlVintSize(tmp, 0, tmp.size)?.let { (sz, nextRel) -> sz to (pos + nextRel) }
        }

        private fun readEbmlVintId(buf: ByteArray, pos: Int, end: Int): Pair<Long, Int>? {
            if (pos >= end) return null
            val first = buf[pos].toInt() and 0xFF
            if (first == 0) return null
            var len = 1
            var mask = 0x80
            while (len <= 4 && (first and mask) == 0) {
                mask = mask ushr 1
                len++
            }
            if (len > 4 || pos + len > end) return null
            var value = first.toLong()
            for (i in 1 until len) {
                value = (value shl 8) or (buf[pos + i].toInt() and 0xFF).toLong()
            }
            return value to (pos + len)
        }

        private fun readEbmlVintSize(buf: ByteArray, pos: Int, end: Int): Pair<Long, Int>? {
            if (pos >= end) return null
            val first = buf[pos].toInt() and 0xFF
            if (first == 0) return null
            var len = 1
            var mask = 0x80
            while (len <= 8 && (first and mask) == 0) {
                mask = mask ushr 1
                len++
            }
            if (len > 8 || pos + len > end) return null
            var value = (first and (mask - 1)).toLong()
            var allOnes = (first and (mask - 1)) == (mask - 1)
            for (i in 1 until len) {
                val b = buf[pos + i].toInt() and 0xFF
                if (b != 0xFF) allOnes = false
                value = (value shl 8) or b.toLong()
            }
            return (if (allOnes) -1L else value) to (pos + len)
        }

        private fun readBigEndianUnsigned(buf: ByteArray, start: Int, len: Int): Long {
            var v = 0L
            for (i in 0 until len) {
                v = (v shl 8) or (buf[start + i].toInt() and 0xFF).toLong()
            }
            return v
        }

        private fun sha256Short(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.take(10).joinToString("") { "%02x".format(it) }
        }
    }
}
