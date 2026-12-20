package com.example.photo.engine.viewer

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.photo.engine.editor.ImageEditorPipeline
import com.example.photo.model.ScreenshotItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class ViewerExportFormat(val label: String, val extension: String) {
    PDF("A4 PDF Document", "pdf"),
    PPTX("PowerPoint Deck (.pptx)", "pptx")
}

enum class SuperDocPreset(val label: String) {
    AUTO_CRISP_SCAN("Auto Crisp Scan"),
    COLOR_DOCUMENT("Color Document"),
    HIGH_CONTRAST_BW("High-Contrast B&W")
}

data class ViewerExportResult(
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val folderDisplay: String
)

/**
 * Real offline exporter for Single-Photo Viewer (`100546.jpg`, `100547.jpg`):
 * - **`Generate PDF/PPT`**: Crisp A4 PDF (`PdfDocument`) or valid 16:9 OOXML `.pptx` deck saved to `Documents/Glimpse_Exports/`.
 * - **`Super Documents`**: Adaptive whiteboard / paper-clean contrast normalization & text sharpening saved to `Pictures/Glimpse/`.
 */
object DocumentAndSlidesExportEngine {

    private const val EXPORTS_DIR = "Glimpse_Exports"

    suspend fun exportToPdfOrPptx(
        context: Context,
        item: ScreenshotItem,
        format: ViewerExportFormat,
        title: String
    ): ViewerExportResult? = withContext(Dispatchers.Default) {
        val bitmap = ImageEditorPipeline.decodeBoundedBitmap(context, item.uri, item.filePath, 2048, item.id)
            ?: return@withContext null
        try {
            val safeTitle = title.trim()
                .replace(Regex("[^A-Za-z0-9_-]"), "_")
                .ifBlank { "Glimpse_Doc" }
            val displayName = "${safeTitle}_${System.currentTimeMillis()}.${format.extension}"
            val bytes = when (format) {
                ViewerExportFormat.PDF -> buildA4PdfBytes(bitmap)
                ViewerExportFormat.PPTX -> buildMinimalPptxBytes(bitmap, safeTitle)
            }
            val mimeType = when (format) {
                ViewerExportFormat.PDF -> "application/pdf"
                ViewerExportFormat.PPTX -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            }
            val outUri = writeBytesToDocumentsExports(context, displayName, mimeType, bytes)
                ?: return@withContext null
            ViewerExportResult(
                uri = outUri,
                displayName = displayName,
                mimeType = mimeType,
                folderDisplay = "Documents/$EXPORTS_DIR"
            )
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    /**
     * Runs adaptive local illumination normalization + crisp text contrast enhancement
     * to turn photographed documents, receipts, or whiteboards into clean scans (`Super Documents`).
     */
    suspend fun enhanceAndSaveSuperDocument(
        context: Context,
        item: ScreenshotItem
    ): ViewerExportResult? = withContext(Dispatchers.Default) {
        val src = ImageEditorPipeline.decodeBoundedBitmap(context, item.uri, item.filePath, 2400, item.id)
            ?: return@withContext null
        val enhanced = applySuperDocumentEnhancement(src)
        try {
            val base = item.filename.substringBeforeLast('.').ifBlank { "Glimpse" }
                .replace(Regex("[^A-Za-z0-9_-]"), "_")
            val displayName = "${base}_SuperDoc_${System.currentTimeMillis()}.jpg"
            val jpegBytes = ByteArrayOutputStream().use { bos ->
                enhanced.compress(Bitmap.CompressFormat.JPEG, 94, bos)
                bos.toByteArray()
            }
            val outUri = writeBytesToPicturesGlimpse(context, displayName, jpegBytes)
                ?: return@withContext null
            ViewerExportResult(
                uri = outUri,
                displayName = displayName,
                mimeType = "image/jpeg",
                folderDisplay = "Pictures/Glimpse"
            )
        } finally {
            if (!src.isRecycled) src.recycle()
            if (enhanced !== src && !enhanced.isRecycled) enhanced.recycle()
        }
    }

    suspend fun saveSuperDocumentBitmap(
        context: Context,
        enhanced: Bitmap,
        sourceFilename: String
    ): ViewerExportResult? = withContext(Dispatchers.IO) {
        val base = sourceFilename.substringBeforeLast('.').ifBlank { "Glimpse" }
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
        val displayName = "${base}_SuperDoc_${System.currentTimeMillis()}.jpg"
        val jpegBytes = ByteArrayOutputStream().use { bos ->
            enhanced.compress(Bitmap.CompressFormat.JPEG, 94, bos)
            bos.toByteArray()
        }
        val outUri = writeBytesToPicturesGlimpse(context, displayName, jpegBytes)
            ?: return@withContext null
        ViewerExportResult(
            uri = outUri,
            displayName = displayName,
            mimeType = "image/jpeg",
            folderDisplay = "Pictures/Glimpse"
        )
    }

    /**
     * Pure pixel-level adaptive paper normalization + edge crispening (no white-box glare).
     * Supports `AUTO_CRISP_SCAN`, `COLOR_DOCUMENT`, and `HIGH_CONTRAST_BW` modes (`103430.jpg`).
     */
    fun applySuperDocumentEnhancement(
        source: Bitmap,
        preset: SuperDocPreset = SuperDocPreset.AUTO_CRISP_SCAN
    ): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        // Step 1: Coarse 16x16 grid local-white background estimation
        val gridX = 16
        val gridY = 16
        val bgGrid = FloatArray(gridX * gridY)
        for (gy in 0 until gridY) {
            val y0 = (gy * h) / gridY
            val y1 = (((gy + 1) * h) / gridY).coerceAtLeast(y0 + 1)
            for (gx in 0 until gridX) {
                val x0 = (gx * w) / gridX
                val x1 = (((gx + 1) * w) / gridX).coerceAtLeast(x0 + 1)
                var topLum = 60f
                val stepY = max(1, (y1 - y0) / 8)
                val stepX = max(1, (x1 - x0) / 8)
                var sumHi = 0f
                var count = 0
                var y = y0
                while (y < y1) {
                    val row = y * w
                    var x = x0
                    while (x < x1) {
                        val c = pixels[row + x]
                        val l = 0.299f * ((c shr 16) and 0xFF) +
                            0.587f * ((c shr 8) and 0xFF) +
                            0.114f * (c and 0xFF)
                        if (l > topLum) topLum = l
                        sumHi += l
                        count++
                        x += stepX
                    }
                    y += stepY
                }
                val mean = if (count > 0) sumHi / count else 180f
                bgGrid[gy * gridX + gx] = (topLum * 0.65f + mean * 0.35f).coerceIn(72f, 255f)
            }
        }

        // Step 2: Bilinear white-balance division + preset-tuned ink & paper contrast
        val paperThreshold = when (preset) {
            SuperDocPreset.AUTO_CRISP_SCAN -> 0.78f
            SuperDocPreset.COLOR_DOCUMENT -> 0.84f
            SuperDocPreset.HIGH_CONTRAST_BW -> 0.72f
        }
        val paperPushGain = when (preset) {
            SuperDocPreset.AUTO_CRISP_SCAN -> 0.65f
            SuperDocPreset.COLOR_DOCUMENT -> 0.48f
            SuperDocPreset.HIGH_CONTRAST_BW -> 0.88f
        }
        val inkGain = when (preset) {
            SuperDocPreset.AUTO_CRISP_SCAN -> 0.42f
            SuperDocPreset.COLOR_DOCUMENT -> 0.28f
            SuperDocPreset.HIGH_CONTRAST_BW -> 0.68f
        }

        val out = IntArray(w * h)
        for (y in 0 until h) {
            val gyF = (y.toFloat() / max(1, h - 1)) * (gridY - 1)
            val gy0 = gyF.toInt().coerceIn(0, gridY - 2)
            val fy = gyF - gy0
            val row = y * w
            for (x in 0 until w) {
                val gxF = (x.toFloat() / max(1, w - 1)) * (gridX - 1)
                val gx0 = gxF.toInt().coerceIn(0, gridX - 2)
                val fx = gxF - gx0

                val g00 = bgGrid[gy0 * gridX + gx0]
                val g10 = bgGrid[gy0 * gridX + gx0 + 1]
                val g01 = bgGrid[(gy0 + 1) * gridX + gx0]
                val g11 = bgGrid[(gy0 + 1) * gridX + gx0 + 1]
                val localWhite = (g00 * (1f - fx) + g10 * fx) * (1f - fy) +
                    (g01 * (1f - fx) + g11 * fx) * fy

                val c = pixels[row + x]
                val normScale = (248f / localWhite).coerceIn(0.95f, 2.3f)
                var r = ((c shr 16) and 0xFF) * normScale
                var g = ((c shr 8) and 0xFF) * normScale
                var b = (c and 0xFF) * normScale

                val lNorm = ((0.299f * r + 0.587f * g + 0.114f * b) / 255f).coerceIn(0f, 1f)
                if (lNorm > paperThreshold) {
                    val push = ((lNorm - paperThreshold) / (1f - paperThreshold)) * paperPushGain
                    r += (252f - r) * push
                    g += (252f - g) * push
                    b += (252f - b) * push
                } else if (lNorm < 0.48f) {
                    val ink = 1f - (0.48f - lNorm) * inkGain
                    r *= ink
                    g *= ink
                    b *= ink
                }

                if (preset == SuperDocPreset.COLOR_DOCUMENT) {
                    val lum = 0.299f * r + 0.587f * g + 0.114f * b
                    r = lum + (r - lum) * 1.14f
                    g = lum + (g - lum) * 1.14f
                    b = lum + (b - lum) * 1.14f
                } else if (preset == SuperDocPreset.HIGH_CONTRAST_BW) {
                    var gray = 0.299f * r + 0.587f * g + 0.114f * b
                    gray = if (gray > 210f) 252f else if (gray < 105f) (gray * 0.45f) else gray
                    r = gray
                    g = gray
                    b = gray
                }

                out[row + x] = (0xFF shl 24) or
                    (r.roundToInt().coerceIn(0, 255) shl 16) or
                    (g.roundToInt().coerceIn(0, 255) shl 8) or
                    b.roundToInt().coerceIn(0, 255)
            }
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            it.setPixels(out, 0, w, 0, 0, w, h)
        }
    }

    internal fun buildA4PdfBytes(bitmap: Bitmap): ByteArray {
        val pdf = PdfDocument()
        val pageW = 1240
        val pageH = 1754
        val margin = 48f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        return try {
            val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, 1).create()
            val page = pdf.startPage(pageInfo)
            val c = page.canvas
            c.drawColor(Color.WHITE)
            val availW = pageW - margin * 2f
            val availH = pageH - margin * 2f
            val scale = min(availW / bitmap.width.toFloat(), availH / bitmap.height.toFloat())
            val drawW = bitmap.width * scale
            val drawH = bitmap.height * scale
            val left = (pageW - drawW) * 0.5f
            val top = (pageH - drawH) * 0.5f
            c.drawBitmap(bitmap, null, RectF(left, top, left + drawW, top + drawH), paint)
            pdf.finishPage(page)

            ByteArrayOutputStream().use { bos ->
                pdf.writeTo(bos)
                bos.toByteArray()
            }
        } finally {
            runCatching { pdf.close() }
        }
    }

    /**
     * Generates a standards-compliant 16:9 OOXML PowerPoint deck (`.pptx`) embedding the photo as Slide 1.
     */
    fun buildMinimalPptxBytes(bitmap: Bitmap, title: String): ByteArray {
        val imgBytes = ByteArrayOutputStream().use { bos ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, bos)
            bos.toByteArray()
        }
        // Slide size: 12192000 x 6858000 EMU (16:9 widescreen, 13.333" x 7.5")
        val slideW = 12192000L
        val slideH = 6858000L
        val margin = 457200L
        val availW = slideW - margin * 2
        val availH = slideH - margin * 2
        val aspect = bitmap.width.toFloat() / max(1, bitmap.height).toFloat()
        var picW = availW
        var picH = (picW / aspect).roundToInt().toLong().coerceAtLeast(1L)
        if (picH > availH) {
            picH = availH
            picW = (picH * aspect).roundToInt().toLong().coerceAtLeast(1L)
        }
        val picX = (slideW - picW) / 2L
        val picY = (slideH - picH) / 2L
        val safeTitle = title.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            fun addTextEntry(path: String, xml: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(xml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            addTextEntry(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="jpg" ContentType="image/jpeg"/>
  <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
  <Override PartName="/ppt/slides/slide1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>
  <Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>
  <Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>
  <Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>
</Types>"""
            )

            addTextEntry(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>"""
            )

            addTextEntry(
                "ppt/presentation.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst>
  <p:sldIdLst><p:sldId id="256" r:id="rId2"/></p:sldIdLst>
  <p:sldSz cx="$slideW" cy="$slideH"/>
  <p:notesSz cx="6858000" cy="9144000"/>
</p:presentation>"""
            )

            addTextEntry(
                "ppt/_rels/presentation.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide1.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="theme/theme1.xml"/>
</Relationships>"""
            )

            addTextEntry(
                "ppt/slideMasters/slideMaster1.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld><p:bg><p:bgPr><a:solidFill><a:srgbClr val="0A0A0D"/></a:solidFill><a:effectLst/></p:bgPr></p:bg><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
  <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
  <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
</p:sldMaster>"""
            )

            addTextEntry(
                "ppt/slideMasters/_rels/slideMaster1.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="../theme/theme1.xml"/>
</Relationships>"""
            )

            addTextEntry(
                "ppt/slideLayouts/slideLayout1.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank">
  <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld>
</p:sldLayout>"""
            )

            addTextEntry(
                "ppt/slideLayouts/_rels/slideLayout1.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
</Relationships>"""
            )

            addTextEntry(
                "ppt/theme/theme1.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="Glimpse">
  <a:themeElements>
    <a:clrScheme name="Glimpse">
      <a:dk1><a:srgbClr val="000000"/></a:dk1><a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>
      <a:dk2><a:srgbClr val="18181B"/></a:dk2><a:lt2><a:srgbClr val="F4F4F5"/></a:lt2>
      <a:accent1><a:srgbClr val="38BDF8"/></a:accent1><a:accent2><a:srgbClr val="34D399"/></a:accent2>
      <a:accent3><a:srgbClr val="FBBF24"/></a:accent3><a:accent4><a:srgbClr val="FB7185"/></a:accent4>
      <a:accent5><a:srgbClr val="A855F7"/></a:accent5><a:accent6><a:srgbClr val="F97316"/></a:accent6>
      <a:hlink><a:srgbClr val="38BDF8"/></a:hlink><a:folHlink><a:srgbClr val="818CF8"/></a:folHlink>
    </a:clrScheme>
    <a:fontScheme name="Glimpse"><a:majorFont><a:latin typeface="Calibri"/></a:majorFont><a:minorFont><a:latin typeface="Calibri"/></a:minorFont></a:fontScheme>
    <a:fmtScheme name="Glimpse"><a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst><a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln></a:lnStyleLst><a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst><a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:bgFillStyleLst></a:fmtScheme>
  </a:themeElements>
</a:theme>"""
            )

            addTextEntry(
                "ppt/slides/slide1.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld>
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr/>
      <p:pic>
        <p:nvPicPr><p:cNvPr id="2" name="$safeTitle"/><p:cNvPicPr/><p:nvPr/></p:nvPicPr>
        <p:blipFill><a:blip r:embed="rId2"/><a:stretch><a:fillRect/></a:stretch></p:blipFill>
        <p:spPr>
          <a:xfrm><a:off x="$picX" y="$picY"/><a:ext cx="$picW" cy="$picH"/></a:xfrm>
          <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
        </p:spPr>
      </p:pic>
    </p:spTree>
  </p:cSld>
</p:sld>"""
            )

            addTextEntry(
                "ppt/slides/_rels/slide1.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/image1.jpg"/>
</Relationships>"""
            )

            zos.putNextEntry(ZipEntry("ppt/media/image1.jpg"))
            zos.write(imgBytes)
            zos.closeEntry()
        }
        return bos.toByteArray()
    }

    internal fun writeBytesToDocumentsExports(
        context: Context,
        displayName: String,
        mimeType: String,
        bytes: ByteArray
    ): Uri? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cv = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/$EXPORTS_DIR")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Files.getContentUri("external"), cv) ?: return null
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                cv.clear()
                cv.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, cv, null, null)
                uri
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), EXPORTS_DIR)
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, displayName)
                FileOutputStream(file).use { it.write(bytes) }
                MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(mimeType), null)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
        } catch (_: Exception) {
            null
        }
    }

    internal fun writeBytesToPicturesGlimpse(
        context: Context,
        displayName: String,
        bytes: ByteArray
    ): Uri? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cv = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Glimpse")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
                resolver.openOutputStream(uri)?.use { it.write(bytes) }
                cv.clear()
                cv.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, cv, null, null)
                uri
            } else {
                @Suppress("DEPRECATION")
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Glimpse")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, displayName)
                FileOutputStream(file).use { it.write(bytes) }
                MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/jpeg"), null)
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }
        } catch (_: Exception) {
            null
        }
    }
}
