package com.example.features.remover

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object OnDeviceRemover {

    suspend fun removeBackground(
        context: Context,
        inputBitmap: Bitmap,
        mode: String = "Auto", // "Auto", "Chroma-key (Global)", "Chroma-key (Connected)", "Corner-based"
        tolerance: Int = 40,
        targetColor: Int? = null,
        touchX: Int = -1,
        touchY: Int = -1
    ): Bitmap = withContext(Dispatchers.Default) {
        try {
            when (mode) {
                "Auto" -> {
                    // 1. Try ML Kit General Subject Segmentation (people, products, pets, objects)
                    val subjectResult = trySubjectSegmentation(inputBitmap)
                    if (subjectResult != null) {
                        return@withContext subjectResult
                    }

                    // 2. Fallback to bundled ML Kit Selfie Segmenter
                    val selfieResult = trySelfieSegmentation(inputBitmap)
                    if (selfieResult != null) {
                        return@withContext selfieResult
                    }

                    // 3. Final fallback to boundary corner-based color keying
                    removeCornerBased(inputBitmap, tolerance)
                }
                "Chroma-key (Global)" -> {
                    val colorToMatch = targetColor ?: if (touchX >= 0 && touchY >= 0 && touchX < inputBitmap.width && touchY < inputBitmap.height) {
                        inputBitmap.getPixel(touchX, touchY)
                    } else {
                        inputBitmap.getPixel(0, 0)
                    }
                    removeColorGlobal(inputBitmap, colorToMatch, tolerance)
                }
                "Chroma-key (Connected)" -> {
                    val colorToMatch = targetColor ?: if (touchX >= 0 && touchY >= 0 && touchX < inputBitmap.width && touchY < inputBitmap.height) {
                        inputBitmap.getPixel(touchX, touchY)
                    } else {
                        inputBitmap.getPixel(0, 0)
                    }
                    val startX = if (touchX >= 0) touchX else 0
                    val startY = if (touchY >= 0) touchY else 0
                    removeColorConnected(inputBitmap, startX, startY, colorToMatch, tolerance)
                }
                "Corner-based" -> {
                    removeCornerBased(inputBitmap, tolerance)
                }
                else -> {
                    fallbackBackgroundRemoval(inputBitmap, tolerance)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            fallbackBackgroundRemoval(inputBitmap, tolerance)
        }
    }

    private fun trySubjectSegmentation(inputBitmap: Bitmap): Bitmap? {
        return try {
            val options = SubjectSegmenterOptions.Builder()
                .enableForegroundConfidenceMask()
                .build()
            val segmenter = SubjectSegmentation.getClient(options)
            val image = InputImage.fromBitmap(inputBitmap, 0)
            val result = Tasks.await(segmenter.process(image))
            val maskBuffer = result.foregroundConfidenceMask ?: run {
                segmenter.close()
                return null
            }

            val width = inputBitmap.width
            val height = inputBitmap.height
            val totalPixels = width * height
            val pixels = IntArray(totalPixels)
            inputBitmap.getPixels(pixels, 0, width, 0, 0, width, height)

            maskBuffer.rewind()
            var transparentCount = 0
            for (i in 0 until totalPixels) {
                val confidence = if (maskBuffer.hasRemaining()) maskBuffer.get() else 1.0f
                val alphaFactor = smoothAlpha(confidence, low = 0.25f, high = 0.70f)
                if (alphaFactor <= 0.02f) {
                    pixels[i] = Color.TRANSPARENT
                    transparentCount++
                } else if (alphaFactor < 0.99f) {
                    val c = pixels[i]
                    val a = (Color.alpha(c) * alphaFactor).toInt().coerceIn(0, 255)
                    pixels[i] = (a shl 24) or (c and 0x00FFFFFF)
                }
            }
            segmenter.close()

            val removedRatio = transparentCount.toFloat() / totalPixels.toFloat()
            if (removedRatio > 0.96f || removedRatio < 0.01f) {
                null
            } else {
                val outputBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                outputBitmap.setPixels(pixels, 0, width, 0, 0, width, height)
                outputBitmap
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun trySelfieSegmentation(inputBitmap: Bitmap): Bitmap? {
        return try {
            val options = SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                .build()
            val segmenter = Segmentation.getClient(options)
            val image = InputImage.fromBitmap(inputBitmap, 0)

            val maskResult = Tasks.await(segmenter.process(image))
            val maskBuffer = maskResult.buffer
            val maskWidth = maskResult.width
            val maskHeight = maskResult.height

            val width = inputBitmap.width
            val height = inputBitmap.height
            val totalPixels = width * height
            val pixels = IntArray(totalPixels)
            inputBitmap.getPixels(pixels, 0, width, 0, 0, width, height)

            val maskArray = FloatArray(maskWidth * maskHeight)
            maskBuffer.rewind()
            for (i in 0 until maskWidth * maskHeight) {
                maskArray[i] = if (maskBuffer.hasRemaining()) maskBuffer.float else 1.0f
            }

            val scaleX = maskWidth.toFloat() / width
            val scaleY = maskHeight.toFloat() / height
            var transparentCount = 0

            for (y in 0 until height) {
                for (x in 0 until width) {
                    val index = y * width + x
                    val maskX = (x * scaleX).toInt().coerceIn(0, maskWidth - 1)
                    val maskY = (y * scaleY).toInt().coerceIn(0, maskHeight - 1)
                    val confidence = maskArray[maskY * maskWidth + maskX]

                    val alphaFactor = smoothAlpha(confidence, low = 0.25f, high = 0.65f)
                    if (alphaFactor <= 0.02f) {
                        pixels[index] = Color.TRANSPARENT
                        transparentCount++
                    } else if (alphaFactor < 0.99f) {
                        val c = pixels[index]
                        val a = (Color.alpha(c) * alphaFactor).toInt().coerceIn(0, 255)
                        pixels[index] = (a shl 24) or (c and 0x00FFFFFF)
                    }
                }
            }
            segmenter.close()

            if (transparentCount.toFloat() / totalPixels.toFloat() > 0.96f) {
                null
            } else {
                val outputBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                outputBitmap.setPixels(pixels, 0, width, 0, 0, width, height)
                outputBitmap
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun smoothAlpha(confidence: Float, low: Float, high: Float): Float {
        if (confidence <= low) return 0f
        if (confidence >= high) return 1f
        val t = (confidence - low) / (high - low)
        return t * t * (3f - 2f * t)
    }

    private fun removeColorGlobal(inputBitmap: Bitmap, targetColor: Int, tolerance: Int): Bitmap {
        val width = inputBitmap.width
        val height = inputBitmap.height
        val outputBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height)
        inputBitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val rTarget = Color.red(targetColor)
        val gTarget = Color.green(targetColor)
        val bTarget = Color.blue(targetColor)

        for (i in pixels.indices) {
            val color = pixels[i]
            val r = Color.red(color)
            val g = Color.green(color)
            val b = Color.blue(color)

            val distance = Math.sqrt(
                Math.pow((r - rTarget).toDouble(), 2.0) +
                Math.pow((g - gTarget).toDouble(), 2.0) +
                Math.pow((b - bTarget).toDouble(), 2.0)
            )

            if (distance < tolerance) {
                pixels[i] = Color.TRANSPARENT
            }
        }
        outputBitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return outputBitmap
    }

    private fun removeColorConnected(
        inputBitmap: Bitmap,
        startX: Int,
        startY: Int,
        targetColor: Int,
        tolerance: Int
    ): Bitmap {
        val width = inputBitmap.width
        val height = inputBitmap.height
        val outputBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height)
        inputBitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val rTarget = Color.red(targetColor)
        val gTarget = Color.green(targetColor)
        val bTarget = Color.blue(targetColor)

        val visited = java.util.BitSet(width * height)
        val queue = java.util.LinkedList<Int>()

        val startIdx = startY * width + startX
        if (startX in 0 until width && startY in 0 until height) {
            queue.add(startIdx)
            visited.set(startIdx)
        }

        while (!queue.isEmpty()) {
            val idx = queue.poll() ?: break
            val cy = idx / width
            val cx = idx % width

            pixels[idx] = Color.TRANSPARENT

            val neighbors = arrayOf(
                cx + 1 to cy,
                cx - 1 to cy,
                cx to cy + 1,
                cx to cy - 1
            )

            for ((nx, ny) in neighbors) {
                if (nx in 0 until width && ny in 0 until height) {
                    val nIdx = ny * width + nx
                    if (!visited.get(nIdx)) {
                        val color = pixels[nIdx]
                        val r = Color.red(color)
                        val g = Color.green(color)
                        val b = Color.blue(color)

                        val distance = Math.sqrt(
                            Math.pow((r - rTarget).toDouble(), 2.0) +
                            Math.pow((g - gTarget).toDouble(), 2.0) +
                            Math.pow((b - bTarget).toDouble(), 2.0)
                        )

                        if (distance < tolerance) {
                            queue.add(nIdx)
                            visited.set(nIdx)
                        }
                    }
                }
            }
        }

        outputBitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return outputBitmap
    }

    private fun removeCornerBased(inputBitmap: Bitmap, tolerance: Int): Bitmap {
        val width = inputBitmap.width
        val height = inputBitmap.height
        val outputBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height)
        inputBitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val corners = listOf(
            pixels[0],
            pixels[width - 1],
            pixels[(height - 1) * width],
            pixels[height * width - 1]
        )

        val visited = java.util.BitSet(width * height)
        val queue = java.util.LinkedList<Int>()

        for (idx in listOf(0, width - 1, (height - 1) * width, height * width - 1)) {
            queue.add(idx)
            visited.set(idx)
        }

        while (!queue.isEmpty()) {
            val idx = queue.poll() ?: break
            val cy = idx / width
            val cx = idx % width

            pixels[idx] = Color.TRANSPARENT

            val neighbors = arrayOf(
                cx + 1 to cy,
                cx - 1 to cy,
                cx to cy + 1,
                cx to cy - 1
            )

            for ((nx, ny) in neighbors) {
                if (nx in 0 until width && ny in 0 until height) {
                    val nIdx = ny * width + nx
                    if (!visited.get(nIdx)) {
                        val color = pixels[nIdx]
                        val r = Color.red(color)
                        val g = Color.green(color)
                        val b = Color.blue(color)

                        var matchesCorner = false
                        for (cornerColor in corners) {
                            val rC = Color.red(cornerColor)
                            val gC = Color.green(cornerColor)
                            val bC = Color.blue(cornerColor)

                            val distance = Math.sqrt(
                                Math.pow((r - rC).toDouble(), 2.0) +
                                Math.pow((g - gC).toDouble(), 2.0) +
                                Math.pow((b - bC).toDouble(), 2.0)
                            )
                            if (distance < tolerance) {
                                matchesCorner = true
                                break
                            }
                        }

                        if (matchesCorner) {
                            queue.add(nIdx)
                            visited.set(nIdx)
                        }
                    }
                }
            }
        }

        outputBitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return outputBitmap
    }

    private fun fallbackBackgroundRemoval(inputBitmap: Bitmap, tolerance: Int): Bitmap {
        val width = inputBitmap.width
        val height = inputBitmap.height
        val outputBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(width * height)
        inputBitmap.getPixels(pixels, 0, width, 0, 0, width, height)

        val targetColor = pixels[0]
        val rTarget = Color.red(targetColor)
        val gTarget = Color.green(targetColor)
        val bTarget = Color.blue(targetColor)

        for (i in pixels.indices) {
            val color = pixels[i]
            val r = Color.red(color)
            val g = Color.green(color)
            val b = Color.blue(color)

            if (Math.abs(r - rTarget) < tolerance &&
                Math.abs(g - gTarget) < tolerance &&
                Math.abs(b - bTarget) < tolerance) {
                pixels[i] = Color.TRANSPARENT
            }
        }
        outputBitmap.setPixels(pixels, 0, width, 0, 0, width, height)
        return outputBitmap
    }
}
