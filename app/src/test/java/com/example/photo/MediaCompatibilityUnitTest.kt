package com.example.photo

import com.example.photo.engine.notifications.PlayfulNotificationRepository
import com.example.photo.engine.player.PlaybackHealthMonitor
import com.example.photo.ui.screens.collections.GifsCollectionHelper
import com.example.photo.ui.screens.settings.RichNoteBlock
import com.example.photo.ui.screens.settings.parseRichReleaseNotes
import com.example.photo.util.ExtendedImageBinaryHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Calendar
import java.util.zip.Deflater

class MediaCompatibilityUnitTest {

    // ─── ICO Synthetic Fixtures ───

    @Test
    fun ico_selectsLargestEntry_andDecodes32BitDib() {
        val w = 2
        val h = 2
        val dibHeaderSize = 40
        val pixelBytesSize = w * h * 4
        val entrySize = dibHeaderSize + pixelBytesSize
        val totalSize = 6 + 32 + entrySize

        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        // ICONDIR
        buf.putShort(0) // reserved
        buf.putShort(1) // type = ICO
        buf.putShort(2) // count = 2
        // Entry 0: 1x1 dummy
        buf.put(1); buf.put(1); buf.put(0); buf.put(0)
        buf.putShort(1); buf.putShort(32)
        buf.putInt(entrySize); buf.putInt(38)
        // Entry 1: 2x2 target
        buf.put(2); buf.put(2); buf.put(0); buf.put(0)
        buf.putShort(1); buf.putShort(32)
        buf.putInt(entrySize); buf.putInt(38)
        // DIB header (bottom-up: height = h * 2)
        buf.putInt(dibHeaderSize)
        buf.putInt(w)
        buf.putInt(h * 2)
        buf.putShort(1) // planes
        buf.putShort(32) // bpp
        buf.putInt(0) // BI_RGB
        buf.putInt(pixelBytesSize)
        buf.putInt(0); buf.putInt(0); buf.putInt(0); buf.putInt(0)
        // Bottom row (y=1 in output): Blue, Green
        buf.put(255.toByte()); buf.put(0); buf.put(0); buf.put(255.toByte())
        buf.put(0); buf.put(255.toByte()); buf.put(0); buf.put(255.toByte())
        // Top row (y=0 in output): Red, White(semi-alpha)
        buf.put(0); buf.put(0); buf.put(255.toByte()); buf.put(255.toByte())
        buf.put(255.toByte()); buf.put(255.toByte()); buf.put(255.toByte()); buf.put(128.toByte())

        val raw = buf.array()
        val largest = ExtendedImageBinaryHelpers.selectLargestIcoEntry(raw)
        assertNotNull(largest)
        assertEquals(2, largest!!.width)
        assertEquals(2, largest.height)

        val decoded = ExtendedImageBinaryHelpers.decodeIcoDibPixels(raw, largest.offset, largest.size, 2, 2)
        assertNotNull(decoded)
        assertEquals(2, decoded!!.width)
        assertEquals(2, decoded.height)
        assertEquals(0xFFFF0000.toInt(), decoded.pixels[0]) // Red top-left
        assertEquals(0x80FFFFFF.toInt(), decoded.pixels[1]) // Semi-transparent white top-right
        assertEquals(0xFF0000FF.toInt(), decoded.pixels[2]) // Blue bottom-left
        assertEquals(0xFF00FF00.toInt(), decoded.pixels[3]) // Green bottom-right
    }

    @Test
    fun ico_rejectsTruncatedOrInvalidBytes() {
        assertNull(ExtendedImageBinaryHelpers.selectLargestIcoEntry(byteArrayOf(0, 1, 2)))
        assertNull(ExtendedImageBinaryHelpers.selectLargestIcoEntry(ByteArray(32)))
    }

    // ─── TIFF Synthetic Fixtures ───

    private fun buildSyntheticTiff(
        width: Int,
        height: Int,
        compression: Int,
        strips: List<ByteArray>,
        rowsPerStrip: Int = height,
        orientation: Int = 1
    ): ByteArray {
        val tagCount = 8
        val ifdOffset = 8
        val ifdSize = 2 + tagCount * 12 + 4
        var cursor = ifdOffset + ifdSize

        val offsetsOffset = if (strips.size > 1) cursor.also { cursor += strips.size * 4 } else 0
        val countsOffset = if (strips.size > 1) cursor.also { cursor += strips.size * 4 } else 0
        val stripOffsets = IntArray(strips.size)
        for (i in strips.indices) {
            stripOffsets[i] = cursor
            cursor += strips[i].size
        }

        val buf = ByteBuffer.allocate(cursor).order(ByteOrder.LITTLE_ENDIAN)
        buf.put('I'.code.toByte()); buf.put('I'.code.toByte())
        buf.putShort(42)
        buf.putInt(ifdOffset)
        buf.putShort(tagCount.toShort())

        fun putTag(tag: Int, type: Int, count: Int, value: Int) {
            buf.putShort(tag.toShort())
            buf.putShort(type.toShort())
            buf.putInt(count)
            buf.putInt(value)
        }

        putTag(256, 4, 1, width)
        putTag(257, 4, 1, height)
        putTag(259, 3, 1, compression)
        putTag(273, 4, strips.size, if (strips.size == 1) stripOffsets[0] else offsetsOffset)
        putTag(274, 3, 1, orientation)
        putTag(277, 3, 1, 3) // RGB
        putTag(278, 4, 1, rowsPerStrip)
        putTag(279, 4, strips.size, if (strips.size == 1) strips[0].size else countsOffset)
        buf.putInt(0) // next IFD

        if (strips.size > 1) {
            stripOffsets.forEach { buf.putInt(it) }
            strips.forEach { buf.putInt(it.size) }
        }
        strips.forEach { buf.put(it) }
        return buf.array()
    }

    @Test
    fun tiff_uncompressedMultiStrip_decodesAccuratelyWithOrientation() {
        val row0 = byteArrayOf(255.toByte(), 0, 0, 0, 255.toByte(), 0) // Red, Green
        val row1 = byteArrayOf(0, 0, 255.toByte(), 255.toByte(), 255.toByte(), 255.toByte()) // Blue, White
        val tiff = buildSyntheticTiff(width = 2, height = 2, compression = 1, strips = listOf(row0, row1), rowsPerStrip = 1, orientation = 6)

        val decoded = ExtendedImageBinaryHelpers.decodeTiffToArgbPixels(tiff)
        assertNotNull(decoded)
        assertEquals(6, decoded!!.orientation)
        assertEquals(0xFFFF0000.toInt(), decoded.pixels[0])
        assertEquals(0xFF00FF00.toInt(), decoded.pixels[1])
        assertEquals(0xFF0000FF.toInt(), decoded.pixels[2])
        assertEquals(0xFFFFFFFF.toInt(), decoded.pixels[3])
    }

    @Test
    fun tiff_deflateCompressed_decodesAccurately() {
        val rawRgb = byteArrayOf(10, 20, 30, 40, 50, 60) // 2x1 RGB
        val deflater = Deflater()
        deflater.setInput(rawRgb)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val tmp = ByteArray(64)
        while (!deflater.finished()) out.write(tmp, 0, deflater.deflate(tmp))
        deflater.end()

        val tiff = buildSyntheticTiff(width = 2, height = 1, compression = 8, strips = listOf(out.toByteArray()))
        val decoded = ExtendedImageBinaryHelpers.decodeTiffToArgbPixels(tiff)
        assertNotNull(decoded)
        assertEquals((0xFF shl 24) or (10 shl 16) or (20 shl 8) or 30, decoded!!.pixels[0])
        assertEquals((0xFF shl 24) or (40 shl 16) or (50 shl 8) or 60, decoded.pixels[1])
    }

    @Test
    fun tiff_packBits_decodesRunAndLiteralCorrectly() {
        // PackBits: -2 (repeat 3x) 0xAA, 1 (literal 2 bytes) 0x11, 0x22
        val packed = byteArrayOf((-2).toByte(), 0xAA.toByte(), 1, 0x11, 0x22)
        val result = ExtendedImageBinaryHelpers.decodePackBits(packed, 0, packed.size, 5)
        assertEquals(5, result.size)
        assertEquals(0xAA.toByte(), result[0])
        assertEquals(0xAA.toByte(), result[1])
        assertEquals(0xAA.toByte(), result[2])
        assertEquals(0x11.toByte(), result[3])
        assertEquals(0x22.toByte(), result[4])
    }

    @Test
    fun tiff_lzw_decodesClearAndLiteralsAndEoi() {
        // 9-bit MSB-first codes: Clear(256), 'A'(65), 'B'(66), EOI(257)
        val codes = intArrayOf(256, 65, 66, 257)
        val out = ByteArrayOutputStream()
        var acc = 0
        var bits = 0
        for (c in codes) {
            acc = (acc shl 9) or c
            bits += 9
            while (bits >= 8) {
                bits -= 8
                out.write((acc shr bits) and 0xFF)
            }
        }
        if (bits > 0) out.write((acc shl (8 - bits)) and 0xFF)
        val lzwBytes = out.toByteArray()
        val decoded = ExtendedImageBinaryHelpers.decodeTiffLzw(lzwBytes, 0, lzwBytes.size, 2)
        assertNotNull(decoded)
        assertEquals(65.toByte(), decoded!![0])
        assertEquals(66.toByte(), decoded[1])
    }

    // ─── RAW Embedded JPEG Extraction ───

    @Test
    fun raw_extractsLargestEmbeddedJpegPreview_andRejectsTooSmall() {
        val fakeRaw = ByteArrayOutputStream()
        fakeRaw.write(ByteArray(128)) // RAW header noise
        fakeRaw.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()))
        fakeRaw.write(ByteArray(20_000) { 0x42 })
        fakeRaw.write(byteArrayOf(0xFF.toByte(), 0xD9.toByte()))
        val bytes = fakeRaw.toByteArray()

        val range = ExtendedImageBinaryHelpers.findLargestEmbeddedJpeg(bytes)
        assertNotNull(range)
        assertEquals(128, range!!.start)
        assertEquals(20_006, range.length)

        assertNull(ExtendedImageBinaryHelpers.findLargestEmbeddedJpeg(ByteArray(1024)))
    }

    // ─── PlaybackHealthMonitor ───

    @Test
    fun playbackHealthMonitor_distinguishesLocalVsStreamLagLabel() {
        val monitor = PlaybackHealthMonitor()
        monitor.startSession("vid_local", effectiveHeightPx = 1080, sourceFps = 60f, isProxyActive = false, isLocalPlayback = true)
        val localAlert = monitor.recordDroppedFrames(count = 40, nowMs = 1_000L)
        assertNotNull(localAlert)
        assertTrue(localAlert!!.message.contains("Decoder/rendering lag"))

        monitor.startSession("vid_stream", effectiveHeightPx = 1080, sourceFps = 60f, isProxyActive = false, isLocalPlayback = false)
        val streamAlert = monitor.recordDroppedFrames(count = 40, nowMs = 2_000L)
        assertNotNull(streamAlert)
        assertTrue(streamAlert!!.message.contains("Playback lag"))
    }

    // ─── PlayfulNotificationRepository ───

    @Test
    fun playfulNotifications_respectQuietHours_festivals_andFlirtyBlocklist() {
        val nightCal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 23) }
        val dayCal = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 14) }
        assertTrue(PlayfulNotificationRepository.isQuietHours(nightCal))
        assertFalse(PlayfulNotificationRepository.isQuietHours(dayCal))

        val rdCal = Calendar.getInstance().apply { set(2026, Calendar.JANUARY, 26, 11, 0) }
        assertEquals("fest_rd", PlayfulNotificationRepository.pickFestivalMessage(rdCal)?.id)

        assertTrue(PlayfulNotificationRepository.isFlirtyContextAllowed(true, 1, setOf("party", "night", "jacket")))
        assertFalse(PlayfulNotificationRepository.isFlirtyContextAllowed(true, 1, setOf("party", "diya", "sari")))
        assertFalse(PlayfulNotificationRepository.isFlirtyContextAllowed(false, 1, setOf("party", "night")))
    }

    // ─── GifsCollectionHelper ───

    @Test
    fun gifsCollectionHelper_filtersActiveGifsOnly() {
        assertTrue(GifsCollectionHelper.isGifMetadata("funny.GIF", "/storage/Download/funny.GIF", "", isVideo = false, isRecycled = false))
        assertFalse(GifsCollectionHelper.isGifMetadata("funny.gif", "/storage/Download/funny.gif", "", isVideo = false, isRecycled = true))
        assertFalse(GifsCollectionHelper.isGifMetadata(".trashed-123-clip.gif", "/storage/Download/.trashed-123-clip.gif", "", isVideo = false, isRecycled = false))
        assertFalse(GifsCollectionHelper.isGifMetadata("pic.png", "/storage/Download/pic.png", "", isVideo = false, isRecycled = false))
        assertFalse(GifsCollectionHelper.isGifMetadata("clip.gif", "/storage/Download/clip.gif", "", isVideo = true, isRecycled = false))
    }

    // ─── Markdown Table & Code Block Parser ───

    @Test
    fun markdownParser_detectsTablesWithAlignmentAndCodeBlocks() {
        val sample = """
            ### Release APKs (`v7.1`)
            | File | Architecture | Size |
            | :--- | :---: | ---: |
            | `app-arm64-v8a-release.apk` | 64-bit ARM | 225 MB |
            | `app-universal-release.apk` | All ABIs | 384 MB |

            ```
            sha256sum app-arm64-v8a-release.apk
            ```
        """.trimIndent()

        val (blocks, _) = parseRichReleaseNotes(sample)
        assertEquals(3, blocks.size)
        val table = blocks[1] as RichNoteBlock.Table
        assertEquals(listOf("File", "Architecture", "Size"), table.headers)
        assertEquals(
            listOf(
                androidx.compose.ui.text.style.TextAlign.Start,
                androidx.compose.ui.text.style.TextAlign.Center,
                androidx.compose.ui.text.style.TextAlign.End
            ),
            table.alignments
        )
        assertEquals(2, table.rows.size)
        assertEquals("`app-arm64-v8a-release.apk`", table.rows[0][0])
        val codeBlock = blocks[2] as RichNoteBlock.CodeBlock
        assertEquals("sha256sum app-arm64-v8a-release.apk", codeBlock.code)
    }

    // ─── Tiled TIFF, RGBA Alpha, Malformed Inputs & Extractor Config ───

    @Test
    fun tiff_tiled2x2_decodesCorrectly() {
        val tagCount = 9
        val ifdOffset = 8
        val ifdSize = 2 + tagCount * 12 + 4
        var cursor = ifdOffset + ifdSize
        val offsetsPos = cursor; cursor += 16 // 4 tiles
        val countsPos = cursor; cursor += 16
        val tiles = listOf(
            byteArrayOf(255.toByte(), 0, 0),   // (0,0) Red
            byteArrayOf(0, 255.toByte(), 0),   // (1,0) Green
            byteArrayOf(0, 0, 255.toByte()),   // (0,1) Blue
            byteArrayOf(255.toByte(), 255.toByte(), 255.toByte()) // (1,1) White
        )
        val tileOffsets = IntArray(4)
        for (i in 0 until 4) { tileOffsets[i] = cursor; cursor += tiles[i].size }
        val buf = ByteBuffer.allocate(cursor).order(ByteOrder.LITTLE_ENDIAN)
        buf.put('I'.code.toByte()); buf.put('I'.code.toByte()); buf.putShort(42); buf.putInt(ifdOffset)
        buf.putShort(tagCount.toShort())
        fun putTag(tag: Int, type: Int, count: Int, value: Int) {
            buf.putShort(tag.toShort()); buf.putShort(type.toShort()); buf.putInt(count); buf.putInt(value)
        }
        putTag(256, 4, 1, 2) // width
        putTag(257, 4, 1, 2) // height
        putTag(259, 3, 1, 1) // uncompressed
        putTag(277, 3, 1, 3) // RGB
        putTag(322, 4, 1, 1) // tileWidth
        putTag(323, 4, 1, 1) // tileLength
        putTag(324, 4, 4, offsetsPos)
        putTag(325, 4, 4, countsPos)
        putTag(274, 3, 1, 1)
        buf.putInt(0)
        tileOffsets.forEach { buf.putInt(it) }
        tiles.forEach { buf.putInt(it.size) }
        tiles.forEach { buf.put(it) }

        val decoded = ExtendedImageBinaryHelpers.decodeTiffToArgbPixels(buf.array())
        assertNotNull(decoded)
        assertEquals(0xFFFF0000.toInt(), decoded!!.pixels[0])
        assertEquals(0xFF00FF00.toInt(), decoded.pixels[1])
        assertEquals(0xFF0000FF.toInt(), decoded.pixels[2])
        assertEquals(0xFFFFFFFF.toInt(), decoded.pixels[3])
    }

    @Test
    fun tiff_malformedHugeOrTruncated_returnsNullSafely() {
        assertNull(ExtendedImageBinaryHelpers.decodeTiffToArgbPixels(byteArrayOf()))
        assertNull(ExtendedImageBinaryHelpers.decodeTiffToArgbPixels(ByteArray(32)))
        val huge = buildSyntheticTiff(width = 9000, height = 9000, compression = 1, strips = listOf(byteArrayOf(0, 0, 0)))
        assertNull(ExtendedImageBinaryHelpers.decodeTiffToArgbPixels(huge))
    }

    @Test
    fun playerFactory_supportsExpectedContainersAndDecoderModes() {
        val exts = com.example.photo.engine.player.UniversalPlayerFactory.SUPPORTED_VIDEO_EXTENSIONS
        listOf("mp4", "mkv", "mov", "webm", "3gp", "ts", "m2ts", "flv", "ogg", "ogm", "avi").forEach {
            assertTrue("Expected container $it to be registered", it in exts)
        }
        assertEquals(
            androidx.media3.exoplayer.DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON,
            com.example.photo.engine.player.UniversalPlayerFactory.resolveExtensionRendererMode(
                com.example.photo.engine.player.VideoDecoderMode.AUTO
            )
        )
    }

    @Test
    fun playPauseDecision_preservesIntentDuringBuffering() {
        val factory = com.example.photo.engine.player.UniversalPlayerFactory
        // Playing intent while buffering: tapping toggle MUST pause (never send duplicate play)
        val pauseDuringBuffer = factory.computePlayPauseDecision(
            isPlaying = false,
            playWhenReady = true,
            playbackState = androidx.media3.common.Player.STATE_BUFFERING
        )
        assertFalse(pauseDuringBuffer.shouldPlay)

        // Paused intent while buffering: tapping toggle MUST resume play
        val resumeDuringBuffer = factory.computePlayPauseDecision(
            isPlaying = false,
            playWhenReady = false,
            playbackState = androidx.media3.common.Player.STATE_BUFFERING
        )
        assertTrue(resumeDuringBuffer.shouldPlay)

        // Separate local vs network LoadControl instances build cleanly
        assertNotNull(factory.buildLoadControl(isNetworkStream = false))
        assertNotNull(factory.buildLoadControl(isNetworkStream = true))
    }

    @Test
    fun playbackHealthMonitor_detectsSoftwareAv1HighRes() {
        assertTrue(PlaybackHealthMonitor.isSoftwareAv1HighRes("c2.android.av1-dav1d.decoder", 2160))
        assertTrue(PlaybackHealthMonitor.isSoftwareAv1HighRes("c2.android.av1.decoder", 1080))
        assertFalse(PlaybackHealthMonitor.isSoftwareAv1HighRes("c2.android.av1-dav1d.decoder", 720))
        assertFalse(PlaybackHealthMonitor.isSoftwareAv1HighRes("c2.mtk.hevc.decoder", 2160))
        assertTrue(PlaybackHealthMonitor.softwareAv1WarningMessage(2160).contains("4K"))
    }

    @Test
    fun aiResourceLifecycleCoordinator_releasesIdleOnly_andTracksPlayback() {
        val coord = com.example.photo.engine.ai.AiResourceLifecycleCoordinator
        coord.resetDiagnosticsForTest()

        var idleReleased = 0
        coord.registerIdleReleaser("idle_engine") {
            idleReleased++
            true
        }
        coord.registerIdleReleaser("busy_engine") { false }

        assertFalse(coord.shouldDeferBackgroundAi())
        coord.onVideoPlaybackStarted()
        coord.onVideoPlaybackStarted() // 2nd concurrent surface
        assertEquals(2, coord.activePlaybackSessionCount())
        assertTrue(coord.shouldDeferBackgroundAi())
        assertEquals(1, idleReleased) // triggered only on 0 -> 1 transition
        assertEquals(1, coord.releasedCount.get())
        assertEquals(1, coord.skippedBusyCount.get())

        // Stopping 1 surface must keep deferral active
        coord.onVideoPlaybackStopped()
        assertEquals(1, coord.activePlaybackSessionCount())
        assertTrue(coord.shouldDeferBackgroundAi())

        // Stopping last surface restores scheduling
        coord.onVideoPlaybackStopped()
        coord.onVideoPlaybackStopped() // clamped at 0
        assertEquals(0, coord.activePlaybackSessionCount())
        assertFalse(coord.shouldDeferBackgroundAi())

        // TRIM_MEMORY_UI_HIDDEN (20) must NOT release AI delegates
        coord.onTrimMemory(20)
        assertEquals(1, idleReleased)

        // TRIM_MEMORY_RUNNING_LOW (10) & BACKGROUND (40) DO release idle delegates
        coord.onTrimMemory(10)
        assertEquals(2, idleReleased)
        coord.onTrimMemory(40)
        assertEquals(3, idleReleased)
        coord.resetDiagnosticsForTest()
    }

    @Test
    fun dynamicPluginHost_manifestParsesEntryClassAndVerifierGuardsFiles() {
        val rawJson = """
            {
              "id": "com.glimpse.sample.plugin",
              "name": "Sample Plugin",
              "version": "2.0.0",
              "type": "VIDEO_TITLE",
              "entryClass": "com.glimpse.plugins.sample.SamplePlugin",
              "minGlimpseVersion": 10
            }
        """.trimIndent()
        val manifest = com.example.photo.engine.extensions.ExtensionManifest.fromJson(rawJson)
        assertNotNull(manifest)
        assertEquals("com.glimpse.plugins.sample.SamplePlugin", manifest!!.entryClass)
        assertEquals("2.0.0", manifest.version)

        val missingFile = java.io.File("does_not_exist_classes.dex")
        assertFalse(com.example.photo.engine.extensions.PluginVerifier.verify(missingFile))
    }
}
