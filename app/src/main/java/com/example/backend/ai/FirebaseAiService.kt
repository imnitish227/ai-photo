package com.example.backend.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Cloud AI service backed exclusively by Firebase AI Logic (`Firebase.ai`).
 * Uses App Check attestation instead of client-side API keys.
 */
class FirebaseAiService {

    private val imageModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_IMAGE,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private val transcribeModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(modelName = MODEL_TRANSCRIBE)
    }

    /**
     * Generates a brand-new image from a text prompt and style via `gemini-nano-banana-2.1`.
     * Never falls back to procedural mock bitmaps; callers surface real errors.
     */
    suspend fun generateImage(
        prompt: String,
        style: String,
        aspectRatio: String
    ): Bitmap {
        val cleanPrompt = prompt.trim()
        require(cleanPrompt.isNotEmpty()) { "Please enter an image prompt first." }

        val styledPrompt = buildString {
            append("Create a high-craft ")
            append(style)
            append(" image: ")
            append(cleanPrompt)
            append(". Framing aspect ratio ")
            append(aspectRatio.trim().ifEmpty { "1:1" })
            append(", rich lighting, crisp detail, balanced composition, no watermark.")
        }

        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                imageModel.generateContent(styledPrompt)
            }
            val bitmap = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
            bitmap ?: throw IllegalStateException("No image was returned by $MODEL_IMAGE.")
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Image generation timed out", e)
            throw IllegalStateException("Image generation timed out after 60 seconds. Please try again.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI image generation failed", e)
            throw IllegalStateException(e.localizedMessage ?: "Image generation failed.", e)
        }
    }

    /**
     * Edits an existing image bitmap using natural-language instructions via `gemini-nano-banana-2.1`.
     * Never falls back to procedural mock bitmaps; callers surface real errors.
     */
    suspend fun editImage(
        inputBitmap: Bitmap,
        editInstruction: String,
        aspectRatio: String
    ): Bitmap {
        val cleanInstruction = editInstruction.trim()
        require(cleanInstruction.isNotEmpty()) { "Please describe how to edit the selected image." }

        val preparedBitmap = downscaleIfNeeded(inputBitmap, maxDimension = MAX_INPUT_IMAGE_PX)
        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                imageModel.generateContent(
                    content {
                        image(preparedBitmap)
                        text(
                            "Edit this image according to the following instruction while preserving identity and natural lighting where appropriate (target framing ${aspectRatio.trim().ifEmpty { "1:1" }}): $cleanInstruction"
                        )
                    }
                )
            }
            val bitmap = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image
            bitmap ?: throw IllegalStateException("No edited image was returned by $MODEL_IMAGE.")
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Image editing timed out", e)
            throw IllegalStateException("Image editing timed out after 60 seconds. Please try again.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI image editing failed", e)
            throw IllegalStateException(e.localizedMessage ?: "Image editing failed.", e)
        }
    }

    /**
     * Transcribes recorded audio bytes via `gemini-3.5-transcribe`.
     */
    suspend fun transcribeAudio(
        audioBytes: ByteArray,
        mimeType: String = "audio/mp4",
        modeHint: String = "Accurate verbatim transcription with clean punctuation."
    ): String {
        require(audioBytes.isNotEmpty()) { "Recorded audio is empty." }
        require(audioBytes.size <= MAX_AUDIO_BYTES) {
            "Recording exceeds the 18 MB upload limit. Please record a shorter clip."
        }

        val instruction = "Transcribe this audio accurately. $modeHint Return only the clean transcript text."
        return try {
            val response = withTimeout(AI_TIMEOUT_MS) {
                transcribeModel.generateContent(
                    content {
                        inlineData(bytes = audioBytes, mimeType = mimeType)
                        text(instruction)
                    }
                )
            }
            val transcript = response.text?.trim()
            if (!transcript.isNullOrBlank()) {
                transcript
            } else {
                throw IllegalStateException("Model returned an empty transcript.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Audio transcription timed out", e)
            throw IllegalStateException("Transcription timed out after 60 seconds. Please try again.", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI audio transcription failed", e)
            throw IllegalStateException(e.localizedMessage ?: "Audio transcription failed.", e)
        }
    }

    private fun downscaleIfNeeded(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= maxDimension || largest <= 0) return bitmap
        val ratio = maxDimension.toFloat() / largest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    companion object {
        private const val TAG = "FirebaseAiService"
        const val MODEL_IMAGE = "gemini-nano-banana-2.1"
        const val MODEL_TRANSCRIBE = "gemini-3.5-transcribe"
        private const val AI_TIMEOUT_MS = 60_000L
        private const val MAX_INPUT_IMAGE_PX = 1536
        private const val MAX_AUDIO_BYTES = 18 * 1024 * 1024
    }
}
