package com.example.photo.engine.player

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
import android.view.TextureView
import android.view.View
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Applies hardware `SurfaceTexture.setDefaultBufferSize(targetW, targetH)` downscaling
 * and API 31+ GPU RenderEffect filtering to a TextureView-backed Media3 `PlayerView`
 * so selecting 144p..720p on single-track local videos produces genuine buffer resolution changes.
 */
object RealVideoQualitySurface {

    fun computeEvenTargetBufferDimensions(
        selected: VideoQualityOption,
        nativeWidth: Int,
        nativeHeight: Int
    ): Pair<Int, Int> {
        if (nativeWidth <= 0 || nativeHeight <= 0) return 0 to 0
        val targetShort = selected.targetHeight ?: return nativeWidth to nativeHeight
        val nativeShort = min(nativeWidth, nativeHeight)
        if (targetShort >= nativeShort) {
            return nativeWidth to nativeHeight
        }

        val clampedShort = ((targetShort / 2) * 2).coerceAtLeast(2)
        return if (nativeWidth >= nativeHeight) {
            val aspect = nativeWidth.toFloat() / nativeHeight.toFloat()
            val targetW = ((((clampedShort * aspect).roundToInt()) / 2) * 2).coerceAtLeast(2)
            targetW to clampedShort
        } else {
            val aspect = nativeHeight.toFloat() / nativeWidth.toFloat()
            val targetH = ((((clampedShort * aspect).roundToInt()) / 2) * 2).coerceAtLeast(2)
            clampedShort to targetH
        }
    }

    fun applyBufferScaleToSurfaceView(
        videoSurfaceView: View?,
        selected: VideoQualityOption,
        nativeWidth: Int,
        nativeHeight: Int,
        blurRadiusPx: Float,
        isInPip: Boolean
    ): Pair<Int, Int> {
        val (targetW, targetH) = computeEvenTargetBufferDimensions(
            selected = selected,
            nativeWidth = nativeWidth,
            nativeHeight = nativeHeight
        )
        val textureView = videoSurfaceView as? TextureView
        if (textureView != null && targetW > 0 && targetH > 0) {
            runCatching {
                textureView.surfaceTexture?.setDefaultBufferSize(targetW, targetH)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && videoSurfaceView != null) {
            if (!isInPip && blurRadiusPx > 0.1f) {
                videoSurfaceView.setRenderEffect(
                    AndroidRenderEffect.createBlurEffect(
                        blurRadiusPx,
                        blurRadiusPx,
                        Shader.TileMode.CLAMP
                    )
                )
            } else {
                videoSurfaceView.setRenderEffect(null)
            }
        }
        return targetW to targetH
    }
}
