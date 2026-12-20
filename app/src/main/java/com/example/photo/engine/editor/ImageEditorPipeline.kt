package com.example.photo.engine.editor

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.media.ExifInterface
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import com.example.photo.engine.ai.FaceAligner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Random
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Android Bitmap + Canvas + ML Kit transformation pipeline shared identically
 * between 60fps 1600px interactive preview and full-resolution MediaStore export.
 */
object ImageEditorPipeline {
    const val PREVIEW_MAX_DIM = 1600
    const val EXPORT_MAX_DIM = 4096

    data class SubjectAnalysis(
        val foregroundMask: FloatArray? = null,
        val maskWidth: Int = 0,
        val maskHeight: Int = 0,
        val autoFrameCrop: CropRectNorm = CropRectNorm(0.06f, 0.06f, 0.94f, 0.94f),
        val primaryFaceCenter: NormalizedPoint? = null,
        val detectedFaces: List<DetectedFaceGeometry> = emptyList()
    )

    sealed class OverwriteOriginalResult {
        data class Success(val uri: Uri) : OverwriteOriginalResult()
        data class RequiresWritePermission(val intentSender: IntentSender) : OverwriteOriginalResult()
        data class Error(val message: String) : OverwriteOriginalResult()
    }

    internal fun buildExifTransformSpec(exifOrientation: Int): Pair<Float, Boolean> =
        FaceAligner.resolveExifTransform(exifOrientation)

    internal fun computeExifTransformMatrix(exifOrientation: Int): Matrix {
        val (rotDeg, mirrorX) = buildExifTransformSpec(exifOrientation)
        return Matrix().apply {
            if (rotDeg != 0f) postRotate(rotDeg)
            if (mirrorX) postScale(-1f, 1f)
        }
    }

    private fun readExifOrientation(context: Context, uri: Uri, filePath: String): Int {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val origUri = MediaStore.setRequireOriginal(uri)
                resolver.openInputStream(origUri)?.use { stream ->
                    return ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_UNDEFINED
                    )
                }
            }
        }
        runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                val attr = ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_UNDEFINED
                )
                if (attr != ExifInterface.ORIENTATION_UNDEFINED) return attr
            }
        }
        if (filePath.isNotBlank()) {
            runCatching {
                val file = File(filePath)
                if (file.exists()) {
                    return ExifInterface(filePath).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_UNDEFINED
                    )
                }
            }
        }
        return ExifInterface.ORIENTATION_NORMAL
    }

    private fun orientBitmapByExif(bitmap: Bitmap, exifOrientation: Int): Bitmap {
        val (rotDeg, mirrorX) = buildExifTransformSpec(exifOrientation)
        if (rotDeg == 0f && !mirrorX) return bitmap
        val matrix = computeExifTransformMatrix(exifOrientation)
        val oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (oriented !== bitmap) bitmap.recycle()
        return oriented
    }

    private fun resolveCandidateUris(uri: Uri, imageId: Long = 0L): List<Uri> = buildList {
        if (uri != Uri.EMPTY) add(uri)
        if (imageId > 0L) {
            add(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, imageId))
        }
    }.distinct()

    /**
     * Scoped-storage-safe bounded bitmap decode:
     * 1. Reads via ContentResolver URI stream or FileDescriptor (works across Camera, WhatsApp, Downloads on Android 11-15),
     * 2. Applies EXIF orientation upright,
     * 3. Falls back to ImageDecoder (API 28+, e.g. HEIC) and direct file path only when stream decode fails.
     */
    fun decodeBoundedBitmap(
        context: Context,
        uri: Uri,
        filePath: String,
        maxDimension: Int,
        imageId: Long = 0L
    ): Bitmap? {
        return try {
            val resolver = context.contentResolver
            val candidates = resolveCandidateUris(uri, imageId)
            val primaryUri = candidates.firstOrNull() ?: Uri.EMPTY
            val exifOrientation = readExifOrientation(context, primaryUri, filePath)

            val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            var workingUri: Uri? = null
            for (cand in candidates) {
                runCatching {
                    resolver.openInputStream(cand)?.use {
                        BitmapFactory.decodeStream(it, null, optsBounds)
                    }
                }
                if (optsBounds.outWidth > 0 && optsBounds.outHeight > 0) {
                    workingUri = cand
                    break
                }
                runCatching {
                    resolver.openFileDescriptor(cand, "r")?.use { pfd ->
                        BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, optsBounds)
                    }
                }
                if (optsBounds.outWidth > 0 && optsBounds.outHeight > 0) {
                    workingUri = cand
                    break
                }
            }
            if (workingUri == null && filePath.isNotBlank() && File(filePath).exists()) {
                BitmapFactory.decodeFile(filePath, optsBounds)
            }

            var raw: Bitmap? = null
            var needsExifRotation = true

            val srcW = optsBounds.outWidth
            val srcH = optsBounds.outHeight
            if (srcW > 0 && srcH > 0) {
                var sample = 1
                while ((srcW / sample) > maxDimension * 2 || (srcH / sample) > maxDimension * 2) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                    inMutable = true
                }
                if (workingUri != null) {
                    raw = runCatching {
                        resolver.openInputStream(workingUri)?.use {
                            BitmapFactory.decodeStream(it, null, decodeOpts)
                        }
                    }.getOrNull() ?: runCatching {
                        resolver.openFileDescriptor(workingUri, "r")?.use { pfd ->
                            BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, decodeOpts)
                        }
                    }.getOrNull()
                }

                if (raw == null && filePath.isNotBlank() && File(filePath).exists()) {
                    raw = BitmapFactory.decodeFile(filePath, decodeOpts)
                }
            }

            // HEIC / modern format fallback via ImageDecoder (already applies EXIF orientation internally)
            if (raw == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                for (cand in candidates) {
                    raw = runCatching {
                        val source = ImageDecoder.createSource(resolver, cand)
                        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                            decoder.isMutableRequired = true
                            val w = info.size.width
                            val h = info.size.height
                            val longest = max(w, h)
                            if (longest > maxDimension && longest > 0) {
                                val s = maxDimension.toFloat() / longest.toFloat()
                                decoder.setTargetSize(
                                    (w * s).roundToInt().coerceAtLeast(1),
                                    (h * s).roundToInt().coerceAtLeast(1)
                                )
                            }
                        }
                    }.getOrNull()
                    if (raw != null) {
                        needsExifRotation = false
                        break
                    }
                }
            }

            val nonNullRaw = raw ?: return null
            val upright = if (needsExifRotation) {
                orientBitmapByExif(nonNullRaw, exifOrientation)
            } else {
                nonNullRaw
            }

            val longest = max(upright.width, upright.height)
            if (longest <= maxDimension) {
                if (upright.isMutable && upright.config == Bitmap.Config.ARGB_8888) {
                    upright
                } else {
                    upright.copy(Bitmap.Config.ARGB_8888, true).also { upright.recycle() }
                }
            } else {
                val scale = maxDimension.toFloat() / longest.toFloat()
                val targetW = (upright.width * scale).roundToInt().coerceAtLeast(1)
                val targetH = (upright.height * scale).roundToInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(upright, targetW, targetH, true)
                if (scaled !== upright) upright.recycle()
                if (scaled.isMutable && scaled.config == Bitmap.Config.ARGB_8888) {
                    scaled
                } else {
                    scaled.copy(Bitmap.Config.ARGB_8888, true).also { scaled.recycle() }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Computes foreground segmentation mask (ML Kit Selfie Segmentation with Face Detection fallback)
     * plus Auto Frame crop and face center for Portrait Light.
     */
    suspend fun analyzeSubject(bitmap: Bitmap): SubjectAnalysis = withContext(Dispatchers.Default) {
        val faceDetector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
                .setMinFaceSize(0.08f)
                .build()
        )
        val faces = suspendCancellableCoroutine { cont ->
            faceDetector.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { list -> if (cont.isActive) cont.resume(list) }
                .addOnFailureListener { if (cont.isActive) cont.resume(emptyList()) }
        }.also { runCatching { faceDetector.close() } }

        val w = bitmap.width.toFloat().coerceAtLeast(1f)
        val h = bitmap.height.toFloat().coerceAtLeast(1f)

        val faceGeometries = faces.map { f ->
            val b = f.boundingBox
            val fl = (b.left / w).coerceIn(0f, 1f)
            val ft = (b.top / h).coerceIn(0f, 1f)
            val fr = (b.right / w).coerceIn(fl + 0.02f, 1f)
            val fb = (b.bottom / h).coerceIn(ft + 0.02f, 1f)
            val fw = fr - fl
            val fh = fb - ft
            fun lm(type: Int, fallbackX: Float, fallbackY: Float): NormalizedPoint {
                val p = f.getLandmark(type)?.position ?: return NormalizedPoint(fallbackX, fallbackY)
                return NormalizedPoint((p.x / w).coerceIn(0f, 1f), (p.y / h).coerceIn(0f, 1f))
            }
            DetectedFaceGeometry(
                left = fl,
                top = ft,
                right = fr,
                bottom = fb,
                leftEye = lm(FaceLandmark.LEFT_EYE, fl + fw * 0.34f, ft + fh * 0.38f),
                rightEye = lm(FaceLandmark.RIGHT_EYE, fl + fw * 0.66f, ft + fh * 0.38f),
                noseBase = lm(FaceLandmark.NOSE_BASE, fl + fw * 0.50f, ft + fh * 0.60f),
                mouthCenter = lm(FaceLandmark.MOUTH_BOTTOM, fl + fw * 0.50f, ft + fh * 0.78f),
                leftCheek = lm(FaceLandmark.LEFT_CHEEK, fl + fw * 0.24f, ft + fh * 0.60f),
                rightCheek = lm(FaceLandmark.RIGHT_CHEEK, fl + fw * 0.76f, ft + fh * 0.60f),
                chinPoint = NormalizedPoint(fl + fw * 0.50f, fb - fh * 0.04f),
                foreheadPoint = NormalizedPoint(fl + fw * 0.50f, ft + fh * 0.14f)
            )
        }

        val autoCrop = if (faces.isNotEmpty()) {
            var minL = Float.MAX_VALUE
            var minT = Float.MAX_VALUE
            var maxR = 0f
            var maxB = 0f
            for (f in faces) {
                minL = min(minL, f.boundingBox.left.toFloat())
                minT = min(minT, f.boundingBox.top.toFloat())
                maxR = max(maxR, f.boundingBox.right.toFloat())
                maxB = max(maxB, f.boundingBox.bottom.toFloat())
            }
            val padX = (maxR - minL) * 0.65f
            val padY = (maxB - minT) * 0.75f
            CropRectNorm(
                left = ((minL - padX) / w).coerceIn(0f, 0.4f),
                top = ((minT - padY * 0.8f) / h).coerceIn(0f, 0.4f),
                right = ((maxR + padX) / w).coerceIn(0.6f, 1f),
                bottom = ((maxB + padY * 1.4f) / h).coerceIn(0.6f, 1f)
            ).clamped()
        } else {
            CropRectNorm(0.06f, 0.06f, 0.94f, 0.94f)
        }

        val primaryCenter = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }?.let {
            NormalizedPoint(
                x = (it.boundingBox.exactCenterX() / w).coerceIn(0f, 1f),
                y = (it.boundingBox.exactCenterY() / h).coerceIn(0f, 1f)
            )
        }

        val segmenter = Segmentation.getClient(
            SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                .build()
        )
        val maskResult = suspendCancellableCoroutine<Pair<FloatArray, Pair<Int, Int>>?> { cont ->
            segmenter.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { mask ->
                    val mw = mask.width
                    val mh = mask.height
                    val buf = mask.buffer
                    val arr = FloatArray(mw * mh)
                    buf.rewind()
                    for (i in arr.indices) {
                        arr[i] = if (buf.hasRemaining()) buf.float else 0f
                    }
                    if (cont.isActive) cont.resume(arr to (mw to mh))
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(null)
                }
        }.also { runCatching { segmenter.close() } }

        val finalMask: FloatArray?
        val mw: Int
        val mh: Int
        if (maskResult != null && maskResult.first.any { it > 0.35f }) {
            finalMask = maskResult.first
            mw = maskResult.second.first
            mh = maskResult.second.second
        } else if (primaryCenter != null) {
            // Soft elliptical fallback mask centered on detected face + shoulders
            val fallbackW = bitmap.width.coerceAtMost(256)
            val fallbackH = bitmap.height.coerceAtMost(256)
            finalMask = FloatArray(fallbackW * fallbackH)
            val cx = primaryCenter.x * fallbackW
            val cy = (primaryCenter.y + 0.14f).coerceIn(0f, 1f) * fallbackH
            val rx = fallbackW * 0.28f
            val ry = fallbackH * 0.42f
            for (y in 0 until fallbackH) {
                for (x in 0 until fallbackW) {
                    val dx = (x - cx) / rx
                    val dy = (y - cy) / ry
                    val d = sqrt(dx * dx + dy * dy)
                    finalMask[y * fallbackW + x] = (1f - ((d - 0.65f) / 0.55f)).coerceIn(0f, 1f)
                }
            }
            mw = fallbackW
            mh = fallbackH
        } else {
            finalMask = null
            mw = 0
            mh = 0
        }

        SubjectAnalysis(
            foregroundMask = finalMask,
            maskWidth = mw,
            maskHeight = mh,
            autoFrameCrop = autoCrop,
            primaryFaceCenter = primaryCenter,
            detectedFaces = faceGeometries
        )
    }

    /**
     * Replays the full non-destructive EditorState onto [source] without mutating [source].
     */
    fun renderEditedBitmap(
        source: Bitmap,
        state: EditorState,
        subjectAnalysis: SubjectAnalysis? = null,
        applyGeometryAndCrop: Boolean = true,
        applyCropRect: Boolean = applyGeometryAndCrop,
        applyPerspectivePins: Boolean = applyGeometryAndCrop,
        applyBokeh: Boolean = true,
        applyMosaic: Boolean = true,
        applyDoodleAndMarks: Boolean = true
    ): Bitmap {
        var working = if (applyGeometryAndCrop) {
            applyGeometry(
                source = source,
                state = state,
                applyCropRect = applyCropRect,
                applyPerspectivePins = applyPerspectivePins
            )
        } else {
            source.copy(Bitmap.Config.ARGB_8888, true)
        }

        // 1. Magic Eraser (Telea/onion-peel boundary patch inpainting)
        if (state.magicEraseStrokes.isNotEmpty()) {
            inpaintStrokesOnBitmap(working, state.magicEraseStrokes)
        }

        // 2. Move subject patch lift + background infill
        if (state.moveOps.isNotEmpty()) {
            applyMoveOpsOnBitmap(working, state.moveOps)
        }

        // 3. Touch Up soft blemish smoothing
        if (state.touchUpStrokes.isNotEmpty()) {
            applyTouchUpStrokesOnBitmap(working, state.touchUpStrokes)
        }

        // 3b. Beauty Facial Retouching (ML Kit landmark skin smooth, whitening, tone, dark circles, eye/face contours)
        if (state.beautyParams.hasActiveEdits) {
            BeautyEngine.applyBeauty(working, state.beautyParams, subjectAnalysis?.detectedFaces.orEmpty())
        }

        // 4. Portrait Blur (ML Kit Selfie Segmentation depth bokeh), Bokeh & Mosaic Privacy/Pattern Brush
        if (state.portraitBlurAmount > 0.5f) {
            applyPortraitBlur(working, state.portraitBlurAmount, subjectAnalysis)
        }
        if (applyBokeh && state.bokehParams.isActive) {
            BokehBlurEngine.applyBokeh(working, state.bokehParams, ::fastDownscaleUpscaleBlur)
        }
        if (applyMosaic && state.mosaicStrokes.isNotEmpty()) {
            MosaicEngine.applyMosaicStrokes(working, state.mosaicStrokes, ::fastDownscaleUpscaleBlur)
        }

        // 5. Spatial Convolution: Denoise, Noise Reduction, Unblur, Sharpen, Pop, Enhance, Sharpness
        val totalDenoise = max(state.noiseReduction, state.denoiseAmount)
        val totalSharpen = (
            max(state.sharpenAmount, max(0f, state.sharpness)) +
                state.unblurAmount * 1.15f +
                max(0f, state.enhanceAmount) * 0.28f
            ).coerceAtMost(140f)
        val totalPop = (state.popAmount + max(0f, state.enhanceAmount) * 0.65f + max(0f, state.dehazeAmount) * 0.35f)
            .coerceIn(0f, 130f)
        if (totalDenoise > 0.5f || totalSharpen > 0.5f || totalPop > 0.5f) {
            applySpatialFilterPass(
                bitmap = working,
                denoiseStrength = totalDenoise / 100f,
                sharpenStrength = (totalSharpen + state.unblurAmount * 0.45f) / 100f,
                popStrength = totalPop / 100f
            )
        }

        // 6. Global ColorMatrix + 21 Filter LUTs (includes Exposure, Fading, Dehaze, Color Temp, Contrast, Brightness)
        if (hasColorMatrixAdjustments(state)) {
            val filtered = applyColorMatrixPass(working, state)
            if (filtered !== working) {
                working.recycle()
                working = filtered
            }
        }

        // 7. Selective Per-Pixel Pass (Tone, Highlights, Shade/Shadows, Vibrance, Enhance, Dehaze, Skin/Blue Tone, Portrait Light)
        if (hasSelectiveToneOrHueAdjustments(state)) {
            applySelectivePixelPass(working, state, subjectAnalysis?.primaryFaceCenter)
        }

        // 8. Creative Film Optics & Atmospheric Light Effects (100531.jpg–100535.jpg)
        if (hasFilmOptics(state)) {
            applyFilmOpticsPass(working, state)
        }
        if (state.lightEffectPreset != LightEffectPreset.NONE) {
            LightEffectsEngine.applyLightEffect(working, state.lightEffectPreset, state.lightEffectIntensity)
        }

        // 9. Markup (Pen, Highlighter, Redact Black / Pixelate, Text Annotations) + Doodle & Mark (100539–100540)
        if (state.markupStrokes.isNotEmpty() || state.textAnnotations.isNotEmpty()) {
            applyMarkupPass(working, state)
        }
        if (applyDoodleAndMarks && (state.doodleStrokes.isNotEmpty() || state.markShapes.isNotEmpty())) {
            DoodleMarkEngine.applyDoodleAndMarks(working, state.doodleStrokes, state.markShapes)
        }

        return working
    }

    private fun applyGeometry(
        source: Bitmap,
        state: EditorState,
        applyCropRect: Boolean = true,
        applyPerspectivePins: Boolean = true
    ): Bitmap {
        var current = source.copy(Bitmap.Config.ARGB_8888, true)

        // Perspective keystone warp (4-corner polyToPoly combining Vertical Tilt, Horizontal Skew & Manual Pins)
        val effectiveQuad = HorizonAndPerspectiveEngine.resolveEffectivePerspectiveQuad(
            manualPinQuad = if (applyPerspectivePins) state.perspectiveQuad else PerspectiveQuad(),
            verticalTilt = state.verticalTilt,
            horizontalSkew = state.horizontalSkew
        )
        if (!effectiveQuad.isIdentity) {
            val w = current.width.toFloat()
            val h = current.height.toFloat()
            val srcPts = floatArrayOf(
                effectiveQuad.tl.x * w, effectiveQuad.tl.y * h,
                effectiveQuad.tr.x * w, effectiveQuad.tr.y * h,
                effectiveQuad.br.x * w, effectiveQuad.br.y * h,
                effectiveQuad.bl.x * w, effectiveQuad.bl.y * h
            )
            val dstPts = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
            val polyMatrix = Matrix()
            if (polyMatrix.setPolyToPoly(srcPts, 0, dstPts, 0, 4)) {
                val warped = Bitmap.createBitmap(current.width, current.height, Bitmap.Config.ARGB_8888)
                Canvas(warped).drawBitmap(
                    current,
                    polyMatrix,
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                )
                current.recycle()
                current = warped
            }
        }

        // 90° Rotation -> Fine Straighten -> Center-Pivot Horizontal/Vertical Mirror -> Crop
        val normTurns = FramingTransformController.normalizeQuarterTurns(state.rotationQuarterTurns)
        val hasRotation = normTurns != 0
        val hasMirrorH = state.mirrorHorizontal
        val hasMirrorV = state.mirrorVertical
        val hasStraighten = abs(state.straightenDeg) > 0.05f
        if (hasRotation || hasMirrorH || hasMirrorV || hasStraighten) {
            val cw = current.width
            val ch = current.height
            val (outW, outH) = FramingTransformController.computeRotatedDimensions(cw, ch, normTurns)
            val m = FramingTransformController.buildFramingBitmapMatrix(
                srcWidth = cw,
                srcHeight = ch,
                outWidth = outW,
                outHeight = outH,
                quarterTurns = normTurns,
                straightenDeg = state.straightenDeg,
                mirrorHorizontal = hasMirrorH,
                mirrorVertical = hasMirrorV
            )

            val transformed = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            Canvas(transformed).drawBitmap(
                current,
                m,
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            current.recycle()
            current = transformed
        }

        // Normalized CropRect
        if (applyCropRect && !state.cropRect.isFull) {
            val c = state.cropRect.clamped()
            val cw = current.width
            val ch = current.height
            val left = (c.left * cw).roundToInt().coerceIn(0, cw - 1)
            val top = (c.top * ch).roundToInt().coerceIn(0, ch - 1)
            val width = ((c.right - c.left) * cw).roundToInt().coerceIn(1, cw - left)
            val height = ((c.bottom - c.top) * ch).roundToInt().coerceIn(1, ch - top)
            val cropped = Bitmap.createBitmap(current, left, top, width, height)
            if (cropped !== current) current.recycle()
            current = cropped
        }

        return current
    }

    /**
     * Multi-ring inward boundary diffusion (Telea-style onion-peel inpainting) for Magic Eraser.
     */
    private fun inpaintStrokesOnBitmap(bitmap: Bitmap, strokes: List<EditorStroke>) {
        val w = bitmap.width
        val h = bitmap.height
        val maskBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val maskCanvas = Canvas(maskBitmap)
        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = 0xFFFFFFFF.toInt()
        }
        val minDim = min(w, h).toFloat()
        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            maskPaint.strokeWidth = (stroke.strokeWidthNorm * minDim).coerceAtLeast(8f)
            val path = Path()
            stroke.points.forEachIndexed { i, pt ->
                val px = pt.x * w
                val py = pt.y * h
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            if (stroke.points.size == 1) {
                val pt = stroke.points[0]
                maskCanvas.drawCircle(pt.x * w, pt.y * h, maskPaint.strokeWidth * 0.5f, Paint().apply { color = 0xFFFFFFFF.toInt() })
            } else {
                maskCanvas.drawPath(path, maskPaint)
            }
        }

        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val maskPixels = IntArray(w * h)
        maskBitmap.getPixels(maskPixels, 0, w, 0, 0, w, h)
        maskBitmap.recycle()

        val mask = BooleanArray(w * h) { i -> ((maskPixels[i] ushr 24) and 0xFF) > 64 }
        MagicEraserProcessor.inpaintBitmapWithOptionalTflite(
            context = null,
            bitmap = bitmap,
            mask = mask
        )
    }

    private fun applyMoveOpsOnBitmap(bitmap: Bitmap, ops: List<MovePatchOp>) {
        val w = bitmap.width
        val h = bitmap.height
        val canvas = Canvas(bitmap)
        for (op in ops) {
            val sr = op.sourceRect.clamped()
            val sx = (sr.left * w).roundToInt().coerceIn(0, w - 2)
            val sy = (sr.top * h).roundToInt().coerceIn(0, h - 2)
            val sw = ((sr.right - sr.left) * w).roundToInt().coerceIn(2, w - sx)
            val sh = ((sr.bottom - sr.top) * h).roundToInt().coerceIn(2, h - sy)
            val patch = Bitmap.createBitmap(bitmap, sx, sy, sw, sh)

            // Inpaint vacated box region using stroke representation along center bands
            val fillStrokes = listOf(
                EditorStroke(
                    id = 0L,
                    mode = StrokeMode.MAGIC_ERASE_MASK,
                    colorArgb = 0,
                    strokeWidthNorm = max(sr.width, sr.height) * 0.95f,
                    points = listOf(
                        NormalizedPoint(sr.left + sr.width * 0.25f, sr.top + sr.height * 0.5f),
                        NormalizedPoint(sr.left + sr.width * 0.75f, sr.top + sr.height * 0.5f)
                    )
                )
            )
            inpaintStrokesOnBitmap(bitmap, fillStrokes)

            val dw = sw * op.scale.coerceIn(0.4f, 2f)
            val dh = sh * op.scale.coerceIn(0.4f, 2f)
            val dstLeft = (op.targetCenterX * w - dw * 0.5f).coerceIn(0f, (w - dw).coerceAtLeast(0f))
            val dstTop = (op.targetCenterY * h - dh * 0.5f).coerceIn(0f, (h - dh).coerceAtLeast(0f))
            canvas.drawBitmap(
                patch,
                null,
                RectF(dstLeft, dstTop, dstLeft + dw, dstTop + dh),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            )
            patch.recycle()
        }
    }

    private fun applyTouchUpStrokesOnBitmap(bitmap: Bitmap, strokes: List<EditorStroke>) {
        val w = bitmap.width
        val h = bitmap.height
        val blurred = fastDownscaleUpscaleBlur(bitmap, 10f)
        val maskBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val maskCanvas = Canvas(maskBitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = 0xAAFFFFFF.toInt()
        }
        val minDim = min(w, h).toFloat()
        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            paint.strokeWidth = (stroke.strokeWidthNorm * minDim).coerceAtLeast(10f)
            val path = Path()
            stroke.points.forEachIndexed { idx, p ->
                if (idx == 0) path.moveTo(p.x * w, p.y * h) else path.lineTo(p.x * w, p.y * h)
            }
            maskCanvas.drawPath(path, paint)
        }
        // Composite smoothed layer only inside brush strokes
        val layer = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val lc = Canvas(layer)
        lc.drawBitmap(blurred, 0f, 0f, null)
        lc.drawBitmap(maskBitmap, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        Canvas(bitmap).drawBitmap(layer, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
        blurred.recycle()
        maskBitmap.recycle()
        layer.recycle()
    }

    private fun applyPortraitBlur(bitmap: Bitmap, amount: Float, subjectAnalysis: SubjectAnalysis?) {
        val radius = (amount / 100f * 24f).coerceIn(1f, 25f)
        val blurred = fastDownscaleUpscaleBlur(bitmap, radius)
        val w = bitmap.width
        val h = bitmap.height
        val sharpPx = IntArray(w * h)
        val blurPx = IntArray(w * h)
        bitmap.getPixels(sharpPx, 0, w, 0, 0, w, h)
        blurred.getPixels(blurPx, 0, w, 0, 0, w, h)
        blurred.recycle()

        val mask = subjectAnalysis?.foregroundMask
        val mw = subjectAnalysis?.maskWidth ?: 0
        val mh = subjectAnalysis?.maskHeight ?: 0

        if (mask != null && mw > 0 && mh > 0) {
            for (y in 0 until h) {
                val my = (y * mh / h).coerceIn(0, mh - 1)
                val rowOff = y * w
                val maskRowOff = my * mw
                for (x in 0 until w) {
                    val mx = (x * mw / w).coerceIn(0, mw - 1)
                    val fg = ((mask[maskRowOff + mx] - 0.35f) / 0.40f).coerceIn(0f, 1f)
                    if (fg < 0.99f) {
                        val sp = sharpPx[rowOff + x]
                        val bp = blurPx[rowOff + x]
                        val bg = 1f - fg
                        val r = (((sp shr 16) and 0xFF) * fg + ((bp shr 16) and 0xFF) * bg).roundToInt()
                        val g = (((sp shr 8) and 0xFF) * fg + ((bp shr 8) and 0xFF) * bg).roundToInt()
                        val b = ((sp and 0xFF) * fg + (bp and 0xFF) * bg).roundToInt()
                        sharpPx[rowOff + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                }
            }
        } else {
            // Radial center portrait fallback when no selfie mask exists
            val cx = w * 0.5f
            val cy = h * 0.45f
            val rx = w * 0.34f
            val ry = h * 0.42f
            for (y in 0 until h) {
                val rowOff = y * w
                for (x in 0 until w) {
                    val d = sqrt(((x - cx) / rx) * ((x - cx) / rx) + ((y - cy) / ry) * ((y - cy) / ry))
                    val fg = (1f - ((d - 0.7f) / 0.55f)).coerceIn(0f, 1f)
                    val sp = sharpPx[rowOff + x]
                    val bp = blurPx[rowOff + x]
                    val bg = 1f - fg
                    val r = (((sp shr 16) and 0xFF) * fg + ((bp shr 16) and 0xFF) * bg).roundToInt()
                    val g = (((sp shr 8) and 0xFF) * fg + ((bp shr 8) and 0xFF) * bg).roundToInt()
                    val b = ((sp and 0xFF) * fg + (bp and 0xFF) * bg).roundToInt()
                    sharpPx[rowOff + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }
        bitmap.setPixels(sharpPx, 0, w, 0, 0, w, h)
    }

    fun createFastBlurBitmap(source: Bitmap, radius: Float): Bitmap =
        fastDownscaleUpscaleBlur(source, radius)

    private fun fastDownscaleUpscaleBlur(source: Bitmap, radius: Float): Bitmap {
        val factor = (1f + radius * 0.9f).coerceIn(2f, 24f)
        val smallW = (source.width / factor).roundToInt().coerceAtLeast(16)
        val smallH = (source.height / factor).roundToInt().coerceAtLeast(16)
        val small = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val medium = Bitmap.createScaledBitmap(small, (smallW * 2).coerceAtMost(source.width), (smallH * 2).coerceAtMost(source.height), true)
        small.recycle()
        return Bitmap.createScaledBitmap(medium, source.width, source.height, true).also {
            if (it !== medium) medium.recycle()
            if (it.config != Bitmap.Config.ARGB_8888 || !it.isMutable) {
                // Ensure ARGB_8888 with hasAlpha = true so Mosaic DST_IN / SRC_IN compositing never turns transparent regions black
            }
            it.setHasAlpha(true)
        }
    }

    private fun applySpatialFilterPass(
        bitmap: Bitmap,
        denoiseStrength: Float,
        sharpenStrength: Float,
        popStrength: Float
    ) {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 4 || h < 4) return
        val src = IntArray(w * h)
        bitmap.getPixels(src, 0, w, 0, 0, w, h)
        val dst = src.copyOf()

        val sharpGain = sharpenStrength * 1.45f + popStrength * 0.75f
        val denoiseAlpha = (denoiseStrength * 0.72f).coerceIn(0f, 0.72f)
        val denoiseDiffCap = 36f + denoiseStrength * 28f

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = src[idx]
                val cr = (c shr 16) and 0xFF
                val cg = (c shr 8) and 0xFF
                val cb = c and 0xFF

                val n1 = src[idx - w]
                val n2 = src[idx + w]
                val n3 = src[idx - 1]
                val n4 = src[idx + 1]

                val avgR = (((n1 shr 16) and 0xFF) + ((n2 shr 16) and 0xFF) + ((n3 shr 16) and 0xFF) + ((n4 shr 16) and 0xFF)) * 0.25f
                val avgG = (((n1 shr 8) and 0xFF) + ((n2 shr 8) and 0xFF) + ((n3 shr 8) and 0xFF) + ((n4 shr 8) and 0xFF)) * 0.25f
                val avgB = ((n1 and 0xFF) + (n2 and 0xFF) + (n3 and 0xFF) + (n4 and 0xFF)) * 0.25f

                var outR = cr.toFloat()
                var outG = cg.toFloat()
                var outB = cb.toFloat()

                if (denoiseAlpha > 0.01f) {
                    val delta = abs(outR - avgR) + abs(outG - avgG) + abs(outB - avgB)
                    if (delta < denoiseDiffCap) {
                        val wBlend = denoiseAlpha * (1f - delta / denoiseDiffCap)
                        outR = outR * (1f - wBlend) + avgR * wBlend
                        outG = outG * (1f - wBlend) + avgG * wBlend
                        outB = outB * (1f - wBlend) + avgB * wBlend
                    }
                }

                if (sharpGain > 0.01f) {
                    outR += (outR - avgR) * sharpGain
                    outG += (outG - avgG) * sharpGain
                    outB += (outB - avgB) * sharpGain
                }

                dst[idx] = (0xFF shl 24) or
                    (outR.roundToInt().coerceIn(0, 255) shl 16) or
                    (outG.roundToInt().coerceIn(0, 255) shl 8) or
                    outB.roundToInt().coerceIn(0, 255)
            }
        }
        bitmap.setPixels(dst, 0, w, 0, 0, w, h)
    }

    fun buildCombinedColorMatrix(state: EditorState): ColorMatrix {
        val matrix = ColorMatrix()

        if (state.filterPreset != FilterPreset.ORIGINAL) {
            matrix.postConcat(ColorMatrix(state.filterPreset.blendedMatrix20(state.filterIntensity)))
        }

        // Saturation
        if (abs(state.saturation) > 0.2f) {
            val sat = (1f + state.saturation / 100f).coerceIn(0f, 2f)
            matrix.postConcat(ColorMatrix().apply { setSaturation(sat) })
        }

        // Exposure EV, Contrast, White/Black point, Fading, Dehaze, Warmth & Tint
        val exposureScale = java.lang.Math.pow(2.0, (state.exposure / 65f).toDouble()).toFloat().coerceIn(0.35f, 2.8f)
        val dehazeContrastBoost = state.dehazeAmount / 100f * 0.28f
        val enhanceContrastBoost = state.enhanceAmount / 100f * 0.20f
        val fadeContrastDamp = if (state.fading > 0f) -state.fading / 100f * 0.22f else -state.fading / 100f * 0.12f
        val contrastScale = (
            1f +
                state.contrast / 100f * 0.65f +
                state.popAmount / 100f * 0.14f +
                dehazeContrastBoost +
                enhanceContrastBoost +
                fadeContrastDamp
            ).coerceIn(0.35f, 2.0f)
        val whiteScale = (1f + state.whitePoint / 100f * 0.22f).coerceIn(0.75f, 1.35f)
        val scale = contrastScale * whiteScale * exposureScale
        val blackShift = -state.blackPoint / 100f * 28f -
            (state.dehazeAmount / 100f * 18f) +
            (state.fading / 100f * 32f)
        val brightShift = state.brightness / 100f * 75f + blackShift + 128f * (1f - contrastScale)
        val warmShift = state.warmth / 100f * 36f
        val tintShift = state.tint / 100f * 28f

        val adjustMat = ColorMatrix(
            floatArrayOf(
                scale, 0f, 0f, 0f, brightShift + warmShift,
                0f, scale, 0f, 0f, brightShift - tintShift * 0.55f,
                0f, 0f, scale, 0f, brightShift - warmShift * 0.9f + tintShift * 0.55f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        matrix.postConcat(adjustMat)
        return matrix
    }

    private fun hasColorMatrixAdjustments(state: EditorState): Boolean {
        return state.filterPreset != FilterPreset.ORIGINAL ||
            abs(state.exposure) > 0.2f ||
            abs(state.brightness) > 0.2f ||
            abs(state.contrast) > 0.2f ||
            abs(state.saturation) > 0.2f ||
            abs(state.warmth) > 0.2f ||
            abs(state.tint) > 0.2f ||
            abs(state.whitePoint) > 0.2f ||
            abs(state.blackPoint) > 0.2f ||
            abs(state.fading) > 0.2f ||
            abs(state.enhanceAmount) > 0.2f ||
            abs(state.dehazeAmount) > 0.2f ||
            state.popAmount > 0.2f
    }

    private fun applyColorMatrixPass(source: Bitmap, state: EditorState): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(buildCombinedColorMatrix(state))
        }
        Canvas(out).drawBitmap(source, 0f, 0f, paint)
        return out
    }

    private fun hasSelectiveToneOrHueAdjustments(state: EditorState): Boolean {
        return abs(state.tone) > 0.2f ||
            abs(state.highlights) > 0.2f ||
            abs(state.shadows) > 0.2f ||
            abs(state.vibrance) > 0.2f ||
            abs(state.enhanceAmount) > 0.2f ||
            abs(state.dehazeAmount) > 0.2f ||
            abs(state.skinTone) > 0.2f ||
            abs(state.blueTone) > 0.2f ||
            state.portraitLight > 0.2f
    }

    private fun applySelectivePixelPass(
        bitmap: Bitmap,
        state: EditorState,
        faceCenter: NormalizedPoint?
    ) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val toneAmt = state.tone / 100f
        val hiAmt = state.highlights / 100f
        val shAmt = state.shadows / 100f
        val vibAmt = (state.vibrance + state.enhanceAmount * 0.35f + state.dehazeAmount * 0.25f) / 100f
        val skinAmt = state.skinTone / 100f
        val blueAmt = state.blueTone / 100f
        val pLightAmt = state.portraitLight / 100f

        val lightCx = (faceCenter?.x ?: 0.5f) * w
        val lightCy = (faceCenter?.y ?: 0.38f) * h
        val lightRad = max(w, h) * 0.42f

        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val idx = row + x
                val c = pixels[idx]
                var r = ((c shr 16) and 0xFF).toFloat()
                var g = ((c shr 8) and 0xFF).toFloat()
                var b = (c and 0xFF).toFloat()

                val lum = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f

                // Shadows lift / Highlights recovery + Tone S-curve
                var lumDelta = 0f
                if (abs(shAmt) > 0.005f) {
                    val shadowMask = (1f - lum) * (1f - lum)
                    lumDelta += shadowMask * shAmt * 72f
                }
                if (abs(hiAmt) > 0.005f) {
                    val hiMask = lum * lum
                    lumDelta += hiMask * hiAmt * 64f
                }
                if (abs(toneAmt) > 0.005f) {
                    // Midtone HDR compression / contrast expansion
                    val midMask = 4f * lum * (1f - lum)
                    lumDelta += (if (lum < 0.5f) 1f else -1f) * midMask * toneAmt * 38f
                }

                if (pLightAmt > 0.005f) {
                    val dx = x - lightCx
                    val dy = y - lightCy
                    val d = sqrt(dx * dx + dy * dy) / lightRad
                    if (d < 1f) {
                        val falloff = (1f - d) * (1f - d)
                        lumDelta += falloff * pLightAmt * 48f
                    }
                }

                r += lumDelta
                g += lumDelta
                b += lumDelta

                // Selective Vibrance (boosts/mutes low-chroma colors while protecting already saturated hues)
                if (abs(vibAmt) > 0.005f) {
                    val maxCh = max(r, max(g, b))
                    val minCh = min(r, min(g, b))
                    val curSat = ((maxCh - minCh) / 255f).coerceIn(0f, 1f)
                    val avg = (r + g + b) / 3f
                    val boost = vibAmt * (1f - curSat * 0.72f) * 0.85f
                    r += (r - avg) * boost
                    g += (g - avg) * boost
                    b += (b - avg) * boost
                }

                // Selective Skin Tone protection/warmth (R > G > B hues)
                if (abs(skinAmt) > 0.005f && r > g && g > b && (r - b) > 15f) {
                    val skinMask = ((r - b) / 90f).coerceIn(0f, 1f)
                    r += skinMask * skinAmt * 22f
                    g += skinMask * skinAmt * 14f
                    b -= skinMask * skinAmt * 8f
                }

                // Selective Blue / Sky Tone boost (B dominant)
                if (abs(blueAmt) > 0.005f && b > r + 8f) {
                    val blueMask = ((b - max(r, g)) / 80f).coerceIn(0f, 1f)
                    b += blueMask * blueAmt * 34f
                    g += blueMask * blueAmt * 8f
                    r -= blueMask * blueAmt * 10f
                }

                pixels[idx] = (0xFF shl 24) or
                    (r.roundToInt().coerceIn(0, 255) shl 16) or
                    (g.roundToInt().coerceIn(0, 255) shl 8) or
                    b.roundToInt().coerceIn(0, 255)
            }
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun hasFilmOptics(state: EditorState): Boolean {
        return abs(state.vignette) > 0.2f ||
            (state.skyStyle != SkyStylePreset.NONE && state.skyStyleStrength > 0.2f) ||
            state.lightLeaks > 0.2f ||
            state.halation > 0.2f ||
            state.grain > 0.2f
    }

    private fun applyFilmOpticsPass(bitmap: Bitmap, state: EditorState) {
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val canvas = Canvas(bitmap)

        // Sky Style top gradient
        if (state.skyStyle != SkyStylePreset.NONE && state.skyStyleStrength > 0.2f) {
            val alpha = ((state.skyStyleStrength / 100f) * 145).roundToInt().coerceIn(0, 180)
            val skyColor = when (state.skyStyle) {
                SkyStylePreset.CLEAR_BLUE -> (alpha shl 24) or 0x1D7AFC
                SkyStylePreset.GOLDEN_SUNSET -> (alpha shl 24) or 0xFF8C3B
                SkyStylePreset.DRAMATIC_DUSK -> (alpha shl 24) or 0x56388C
                SkyStylePreset.PASTEL -> (alpha shl 24) or 0xF5A3C7
                SkyStylePreset.NONE -> 0
            }
            val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, h * 0.55f,
                    intArrayOf(skyColor, 0x00000000),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w, h * 0.55f, skyPaint)
        }

        // Light Leaks warm anamorphic corner flare
        if (state.lightLeaks > 0.2f) {
            val alpha = ((state.lightLeaks / 100f) * 150).roundToInt().coerceIn(0, 175)
            val leakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                shader = RadialGradient(
                    w * 0.08f, h * 0.12f, max(w, h) * 0.65f,
                    intArrayOf((alpha shl 24) or 0xFF6B2B, ((alpha / 2) shl 24) or 0xFFB347, 0x00000000),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w, h, leakPaint)
        }

        // Halation warm highlight bloom
        if (state.halation > 0.2f) {
            val alpha = ((state.halation / 100f) * 72).roundToInt().coerceIn(0, 90)
            val halPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
                color = (alpha shl 24) or 0xFF4B28
            }
            canvas.drawRect(0f, 0f, w, h, halPaint)
        }

        // Smooth edge Vignette (positive = dark edge spotlight, negative = bright matte halo)
        if (abs(state.vignette) > 0.2f) {
            val alpha = ((abs(state.vignette) / 100f) * 205).roundToInt().coerceIn(0, 220)
            val edgeColor = if (state.vignette >= 0f) (alpha shl 24) else (alpha shl 24) or 0x00FFFFFF
            val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w * 0.5f, h * 0.5f, max(w, h) * 0.68f,
                    intArrayOf(0x00000000, 0x00000000, edgeColor),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, w, h, vigPaint)
        }

        // Organic Film Grain
        if (state.grain > 0.2f) {
            val bw = bitmap.width
            val bh = bitmap.height
            val px = IntArray(bw * bh)
            bitmap.getPixels(px, 0, bw, 0, 0, bw, bh)
            val strength = (state.grain / 100f * 34f).roundToInt().coerceAtLeast(1)
            val rng = Random(42L)
            for (i in px.indices) {
                val n = rng.nextInt(strength * 2 + 1) - strength
                val c = px[i]
                val r = (((c shr 16) and 0xFF) + n).coerceIn(0, 255)
                val g = (((c shr 8) and 0xFF) + n).coerceIn(0, 255)
                val b = ((c and 0xFF) + n).coerceIn(0, 255)
                px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
            bitmap.setPixels(px, 0, bw, 0, 0, bw, bh)
        }
    }

    private fun applyMarkupPass(bitmap: Bitmap, state: EditorState) {
        val w = bitmap.width
        val h = bitmap.height
        val minDim = min(w, h).toFloat()
        val canvas = Canvas(bitmap)

        // Precompute mosaic source once if any stroke uses pixelate redaction
        val needsMosaic = state.markupStrokes.any { it.mode == StrokeMode.REDACT_PIXELATE }
        val mosaicBitmap: Bitmap? = if (needsMosaic) {
            val blockCols = (w / 16).coerceAtLeast(8)
            val blockRows = (h / 16).coerceAtLeast(8)
            val tiny = Bitmap.createScaledBitmap(bitmap, blockCols, blockRows, false)
            Bitmap.createScaledBitmap(tiny, w, h, false).also { tiny.recycle() }
        } else null

        for (stroke in state.markupStrokes) {
            if (stroke.points.isEmpty()) continue
            val strokePx = (stroke.strokeWidthNorm * minDim).coerceAtLeast(6f)
            if (stroke.mode == StrokeMode.REDACT_PIXELATE && mosaicBitmap != null) {
                val layerMask = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val mc = Canvas(layerMask)
                val mp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = Paint.Cap.SQUARE
                    strokeJoin = Paint.Join.MITER
                    strokeWidth = strokePx * 1.4f
                    color = 0xFFFFFFFF.toInt()
                }
                val path = Path()
                stroke.points.forEachIndexed { idx, p ->
                    if (idx == 0) path.moveTo(p.x * w, p.y * h) else path.lineTo(p.x * w, p.y * h)
                }
                mc.drawPath(path, mp)

                val patchLayer = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val pc = Canvas(patchLayer)
                pc.drawBitmap(mosaicBitmap, 0f, 0f, null)
                pc.drawBitmap(layerMask, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
                canvas.drawBitmap(patchLayer, 0f, 0f, null)
                layerMask.recycle()
                patchLayer.recycle()
            } else {
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeCap = if (stroke.mode == StrokeMode.REDACT_BLACK) Paint.Cap.SQUARE else Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = when (stroke.mode) {
                        StrokeMode.HIGHLIGHTER -> strokePx * 2.2f
                        StrokeMode.REDACT_BLACK -> strokePx * 1.5f
                        else -> strokePx
                    }
                    color = when (stroke.mode) {
                        StrokeMode.HIGHLIGHTER -> (stroke.colorArgb and 0x00FFFFFF) or 0x66000000
                        StrokeMode.REDACT_BLACK -> 0xFF000000.toInt()
                        else -> stroke.colorArgb
                    }
                }
                val path = Path()
                stroke.points.forEachIndexed { idx, p ->
                    if (idx == 0) path.moveTo(p.x * w, p.y * h) else path.lineTo(p.x * w, p.y * h)
                }
                canvas.drawPath(path, paint)
            }
        }
        mosaicBitmap?.recycle()

        // Text annotations (Speech-Bubble Callouts & Custom Typography — 100537.jpg–100538.jpg)
        for (txt in state.textAnnotations) {
            if (txt.text.isBlank()) continue
            val textSizePx = (minDim * 0.048f * txt.fontScale).coerceIn(20f, 140f)
            val baseTf = android.graphics.Typeface.create(
                txt.fontStyle.androidFamily,
                when {
                    txt.fontStyle.weightValue >= 700 && txt.fontStyle.isItalic -> android.graphics.Typeface.BOLD_ITALIC
                    txt.fontStyle.weightValue >= 700 -> android.graphics.Typeface.BOLD
                    txt.fontStyle.isItalic -> android.graphics.Typeface.ITALIC
                    else -> android.graphics.Typeface.NORMAL
                }
            )
            val resolvedTf = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                android.graphics.Typeface.create(baseTf, txt.fontStyle.weightValue.coerceIn(100, 900), txt.fontStyle.isItalic)
            } else baseTf

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = txt.colorArgb
                textSize = textSizePx
                textAlign = Paint.Align.CENTER
                typeface = resolvedTf
                letterSpacing = txt.fontStyle.letterSpacingSp / 16f
                if (txt.bubbleStyle == TextBubbleStyle.PLAIN) {
                    setShadowLayer(4f, 0f, 2f, 0xCC000000.toInt())
                }
            }
            val bounds = Rect()
            textPaint.getTextBounds(txt.text, 0, txt.text.length, bounds)
            val cx = txt.xNorm * w
            val cy = txt.yNorm * h
            val padX = textSizePx * 0.55f
            val padY = textSizePx * 0.36f
            val boxRect = RectF(
                cx - bounds.width() * 0.5f - padX,
                cy - bounds.height() * 0.72f - padY,
                cx + bounds.width() * 0.5f + padX,
                cy + bounds.height() * 0.34f + padY
            )
            canvas.save()
            if (abs(txt.rotationDeg) > 0.1f) {
                canvas.rotate(txt.rotationDeg, cx, cy)
            }
            if (txt.bubbleStyle != TextBubbleStyle.PLAIN && txt.hasBackdrop) {
                val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAA101218.toInt() }
                val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, textSizePx * 0.06f)
                    color = txt.colorArgb
                    if (txt.bubbleStyle == TextBubbleStyle.DASHED_BUBBLE) {
                        pathEffect = android.graphics.DashPathEffect(floatArrayOf(14f, 10f), 0f)
                    }
                }
                val bubblePath = buildAndroidCalloutPath(boxRect, txt.bubbleStyle, textSizePx)
                canvas.drawPath(bubblePath, fillPaint)
                canvas.drawPath(bubblePath, strokePaint)
            }
            canvas.drawText(txt.text, cx, cy, textPaint)
            canvas.restore()
        }
    }

    private fun buildAndroidCalloutPath(rect: RectF, style: TextBubbleStyle, textSizePx: Float): Path {
        val path = Path()
        val tailH = textSizePx * 0.35f
        when (style) {
            TextBubbleStyle.PLAIN -> path.addRect(rect, Path.Direction.CW)
            TextBubbleStyle.ROUNDED_SPEECH, TextBubbleStyle.DASHED_BUBBLE -> {
                val r = textSizePx * 0.42f
                path.addRoundRect(rect, r, r, Path.Direction.CW)
                if (style == TextBubbleStyle.ROUNDED_SPEECH) {
                    val tx = rect.left + rect.width() * 0.28f
                    path.moveTo(tx, rect.bottom)
                    path.lineTo(tx - tailH * 0.4f, rect.bottom + tailH)
                    path.lineTo(tx + tailH * 0.8f, rect.bottom)
                    path.close()
                }
            }
            TextBubbleStyle.TAG_CALLOUT -> {
                val notch = min(rect.height() * 0.42f, textSizePx * 0.55f)
                path.moveTo(rect.left + notch, rect.top)
                path.lineTo(rect.right - notch * 0.3f, rect.top)
                path.lineTo(rect.right, rect.centerY())
                path.lineTo(rect.right - notch * 0.3f, rect.bottom)
                path.lineTo(rect.left + notch, rect.bottom)
                path.lineTo(rect.left, rect.centerY())
                path.close()
            }
            TextBubbleStyle.OVAL_BUBBLE -> {
                path.addOval(rect, Path.Direction.CW)
            }
            TextBubbleStyle.THOUGHT_CLOUD -> {
                val bumps = 8
                val rx = rect.width() * 0.52f
                val ry = rect.height() * 0.52f
                for (i in 0 until bumps) {
                    val ang = 2.0 * Math.PI * i / bumps
                    val bx = rect.centerX() + (kotlin.math.cos(ang) * rx * 0.72f).toFloat()
                    val by = rect.centerY() + (kotlin.math.sin(ang) * ry * 0.72f).toFloat()
                    path.addCircle(bx, by, min(rx, ry) * 0.56f, Path.Direction.CW)
                }
            }
            TextBubbleStyle.COMIC_BURST -> {
                val spikes = 16
                val rx = rect.width() * 0.58f
                val ry = rect.height() * 0.62f
                for (i in 0 until spikes) {
                    val ang = 2.0 * Math.PI * i / spikes
                    val mul = if (i % 2 == 0) 1.0f else 0.74f
                    val px = rect.centerX() + (kotlin.math.cos(ang) * rx * mul).toFloat()
                    val py = rect.centerY() + (kotlin.math.sin(ang) * ry * mul).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
            }
        }
        return path
    }

    /**
     * Replays [state] onto full-resolution original bitmap and strictly saves as a new copy
     * (`<baseName>_edited.<ext>`) via [MediaEditSaver] without modifying the source image.
     */
    suspend fun saveEditedCopyToGallery(
        context: Context,
        sourceUri: Uri,
        sourcePath: String,
        state: EditorState,
        subjectAnalysis: SubjectAnalysis?,
        baseFileName: String,
        imageId: Long = 0L,
        cloudEntity: com.example.photo.engine.db.dao.CloudMediaEntity? = null,
        stripExifLocation: Boolean = false
    ): Uri? = withContext(Dispatchers.IO) {
        val authoritativeUri = resolveCandidateUris(sourceUri, imageId).firstOrNull() ?: sourceUri
        val fullSource = decodeBoundedBitmap(context, authoritativeUri, sourcePath, EXPORT_MAX_DIM, imageId)
            ?: return@withContext null
        val rendered = try {
            renderEditedBitmap(
                source = fullSource,
                state = state,
                subjectAnalysis = subjectAnalysis,
                applyGeometryAndCrop = true
            )
        } finally {
            fullSource.recycle()
        }

        try {
            val mime = if (baseFileName.endsWith(".png", ignoreCase = true)) "image/png" else "image/jpeg"
            MediaEditSaver.saveEditedBitmapAsNewCopy(
                context = context,
                renderedBitmap = rendered,
                sourceUri = authoritativeUri,
                sourcePath = sourcePath,
                originalFilename = baseFileName,
                mimeType = mime,
                cloudEntity = cloudEntity,
                stripExifLocation = stripExifLocation
            )?.newUri
        } catch (_: Exception) {
            null
        } finally {
            if (!rendered.isRecycled) rendered.recycle()
        }
    }

    /**
     * Overwrites the original image in MediaStore (or file:// fallback) after obtaining scoped-storage
     * write consent when required on Android 10/11+.
     */
    suspend fun overwriteOriginalImageInGallery(
        context: Context,
        sourceUri: Uri,
        sourcePath: String,
        state: EditorState,
        subjectAnalysis: SubjectAnalysis?,
        baseFileName: String,
        imageId: Long = 0L
    ): OverwriteOriginalResult = withContext(Dispatchers.IO) {
        val authoritativeUri = resolveCandidateUris(sourceUri, imageId).firstOrNull() ?: sourceUri
        val fullSource = decodeBoundedBitmap(context, authoritativeUri, sourcePath, EXPORT_MAX_DIM, imageId)
            ?: return@withContext OverwriteOriginalResult.Error("Unable to decode original image")
        val rendered = try {
            renderEditedBitmap(
                source = fullSource,
                state = state,
                subjectAnalysis = subjectAnalysis,
                applyGeometryAndCrop = true
            )
        } finally {
            fullSource.recycle()
        }

        val format = if (baseFileName.endsWith(".png", ignoreCase = true)) {
            Bitmap.CompressFormat.PNG
        } else {
            Bitmap.CompressFormat.JPEG
        }

        val encodedBytes = try {
            ByteArrayOutputStream().use { baos ->
                rendered.compress(format, 95, baos)
                baos.toByteArray()
            }
        } finally {
            if (!rendered.isRecycled) rendered.recycle()
        }

        try {
            if (com.example.photo.engine.storage.MediaStorageManager.overwriteFileDirectlyIfPermitted(sourcePath, encodedBytes)) {
                com.example.photo.engine.storage.MediaStorageManager.scanPathsAsync(context, listOf(sourcePath))
                return@withContext OverwriteOriginalResult.Success(authoritativeUri)
            }

            if (authoritativeUri.scheme == "file" && sourcePath.isNotBlank()) {
                val targetFile = File(sourcePath)
                FileOutputStream(targetFile, false).use { it.write(encodedBytes) }
                com.example.photo.engine.storage.MediaStorageManager.scanPathsAsync(context, listOf(targetFile.absolutePath))
                return@withContext OverwriteOriginalResult.Success(authoritativeUri)
            }

            val resolver = context.contentResolver
            val written = try {
                val out = runCatching { resolver.openOutputStream(authoritativeUri, "wt") }.getOrNull()
                    ?: resolver.openOutputStream(authoritativeUri, "w")
                if (out != null) {
                    out.use { it.write(encodedBytes) }
                    true
                } else {
                    false
                }
            } catch (sec: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val pendingIntent = MediaStore.createWriteRequest(resolver, listOf(authoritativeUri))
                    return@withContext OverwriteOriginalResult.RequiresWritePermission(pendingIntent.intentSender)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sec is RecoverableSecurityException) {
                    return@withContext OverwriteOriginalResult.RequiresWritePermission(
                        sec.userAction.actionIntent.intentSender
                    )
                }
                return@withContext OverwriteOriginalResult.Error("Write permission denied by storage provider")
            }

            if (written) {
                runCatching {
                    val cv = ContentValues().apply {
                        put(MediaStore.Images.Media.DATE_MODIFIED, System.currentTimeMillis() / 1000L)
                    }
                    resolver.update(authoritativeUri, cv, null, null)
                }
                OverwriteOriginalResult.Success(authoritativeUri)
            } else {
                OverwriteOriginalResult.Error("Could not open output stream for original image")
            }
        } catch (ex: Exception) {
            OverwriteOriginalResult.Error(ex.message ?: "Failed to overwrite original image")
        }
    }
}
