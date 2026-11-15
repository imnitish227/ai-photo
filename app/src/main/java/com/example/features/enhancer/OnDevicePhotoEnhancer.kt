package com.example.features.enhancer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class OnDevicePhotoEnhancer : PhotoEnhancer {

    companion object {
        private const val MAX_OUTPUT_SIDE_PX = 2400
    }

    override suspend fun enhanceImage(context: Context, input: Bitmap, level: String): Bitmap = withContext(Dispatchers.Default) {
        // Safe 2x super-resolution upscale capped to prevent OOM on large camera photos
        val maxInputSide = max(input.width, input.height)
        val scale = if (maxInputSide * 2 <= MAX_OUTPUT_SIDE_PX) {
            2.0f
        } else if (maxInputSide < MAX_OUTPUT_SIDE_PX) {
            MAX_OUTPUT_SIDE_PX.toFloat() / maxInputSide.toFloat()
        } else {
            1.0f
        }

        val targetWidth = (input.width * scale).toInt().coerceAtLeast(1)
        val targetHeight = (input.height * scale).toInt().coerceAtLeast(1)

        val working = if (targetWidth != input.width || targetHeight != input.height) {
            Bitmap.createScaledBitmap(input, targetWidth, targetHeight, true)
        } else {
            input.copy(Bitmap.Config.ARGB_8888, false)
        }

        val width = working.width
        val height = working.height
        val pixels = IntArray(width * height)
        working.getPixels(pixels, 0, width, 0, 0, width, height)

        val sharpAmount = when (level) {
            "Light" -> 0.45f
            "Medium" -> 0.85f
            "Strong" -> 1.35f
            else -> 0.85f
        }
        val contrastAmount = when (level) {
            "Light" -> 0.14f
            "Medium" -> 0.28f
            "Strong" -> 0.42f
            else -> 0.28f
        }
        val vibranceAmount = when (level) {
            "Light" -> 0.12f
            "Medium" -> 0.24f
            "Strong" -> 0.36f
            else -> 0.24f
        }
        val shadowLift = when (level) {
            "Light" -> 0.04f
            "Medium" -> 0.08f
            "Strong" -> 0.12f
            else -> 0.08f
        }

        // 1. S-curve contrast, shadow recovery, and vibrance preservation
        val tonePixels = IntArray(width * height)
        val luma = FloatArray(width * height)

        for (i in pixels.indices) {
            val c = pixels[i]
            val a = Color.alpha(c)
            val rN = Color.red(c) / 255f
            val gN = Color.green(c) / 255f
            val bN = Color.blue(c) / 255f

            val rTone = applyToneCurve(rN, contrastAmount, shadowLift)
            val gTone = applyToneCurve(gN, contrastAmount, shadowLift)
            val bTone = applyToneCurve(bN, contrastAmount, shadowLift)

            // Vibrance: boost lower-saturation pixels more than already vivid ones
            val maxChannel = max(rTone, max(gTone, bTone))
            val minChannel = min(rTone, min(gTone, bTone))
            val sat = if (maxChannel > 0f) (maxChannel - minChannel) / maxChannel else 0f
            val avg = (rTone + gTone + bTone) / 3f
            val boost = 1f + vibranceAmount * (1f - sat)

            val rFinal = ((avg + (rTone - avg) * boost) * 255f).toInt().coerceIn(0, 255)
            val gFinal = ((avg + (gTone - avg) * boost) * 255f).toInt().coerceIn(0, 255)
            val bFinal = ((avg + (bTone - avg) * boost) * 255f).toInt().coerceIn(0, 255)

            tonePixels[i] = (a shl 24) or (rFinal shl 16) or (gFinal shl 8) or bFinal
            luma[i] = 0.299f * rFinal + 0.587f * gFinal + 0.114f * bFinal
        }

        // 2. Luminance-guided Unsharp Mask (avoids color fringing & amplifies detail cleanly)
        val outPixels = IntArray(width * height)
        System.arraycopy(tonePixels, 0, outPixels, 0, tonePixels.size)

        val edgeThreshold = 4f
        for (y in 1 until height - 1) {
            val rowOffset = y * width
            for (x in 1 until width - 1) {
                val idx = rowOffset + x
                val blurLuma = (
                    luma[idx - width - 1] + 2f * luma[idx - width] + luma[idx - width + 1] +
                    2f * luma[idx - 1] + 4f * luma[idx] + 2f * luma[idx + 1] +
                    luma[idx + width - 1] + 2f * luma[idx + width] + luma[idx + width + 1]
                ) / 16f

                val detail = luma[idx] - blurLuma
                if (abs(detail) > edgeThreshold) {
                    val delta = (detail * sharpAmount).coerceIn(-48f, 48f)
                    val c = tonePixels[idx]
                    val a = Color.alpha(c)
                    val r = (Color.red(c) + delta).toInt().coerceIn(0, 255)
                    val g = (Color.green(c) + delta).toInt().coerceIn(0, 255)
                    val b = (Color.blue(c) + delta).toInt().coerceIn(0, 255)
                    outPixels[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
        }

        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        output.setPixels(outPixels, 0, width, 0, 0, width, height)
        output
    }

    private fun applyToneCurve(v: Float, contrastAmount: Float, shadowLift: Float): Float {
        val lifted = v + shadowLift * (1f - v) * (1f - v)
        val smoothS = lifted * lifted * (3f - 2f * lifted)
        return (lifted * (1f - contrastAmount) + smoothS * contrastAmount).coerceIn(0f, 1f)
    }
}
