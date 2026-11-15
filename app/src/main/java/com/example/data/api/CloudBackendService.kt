package com.example.data.api

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import com.example.BuildConfig
import com.example.features.enhancer.OnDevicePhotoEnhancer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Cloud Backend Service integrating Photoroom's official Background Removal REST API
 * (https://sdk.photoroom.com/v1/segment) alongside image enhancement cloud hooks.
 */
object CloudBackendService {

    private const val PHOTOROOM_SEGMENT_ENDPOINT = "https://sdk.photoroom.com/v1/segment"
    private const val PHOTOROOM_PLACEHOLDER_KEY = "MY_PHOTOROOM_API_KEY"
    private const val MAX_PHOTOROOM_SIDE_PX = 4096

    sealed class BackendProgress {
        data class Uploading(val progress: Int) : BackendProgress()
        data class Processing(val message: String) : BackendProgress()
        data class Downloading(val progress: Int) : BackendProgress()
        data class Success(val result: Bitmap) : BackendProgress()
        data class Error(val message: String) : BackendProgress()
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    fun isPhotoroomApiKeyConfigured(): Boolean {
        val key = BuildConfig.PHOTOROOM_API_KEY.trim()
        return key.isNotEmpty() && key != PHOTOROOM_PLACEHOLDER_KEY
    }

    /**
     * Calls Photoroom's official Background Remover API (POST https://sdk.photoroom.com/v1/segment)
     * with multipart/form-data (`image_file`, `format=png`, optional `bg_color` and `crop`)
     * and optional HD edge precision header (`pr-hd-background-removal: auto`).
     */
    fun removeBackgroundCloud(
        context: Context,
        input: Bitmap,
        hdRemoval: Boolean = true,
        bgColorHex: String? = null,
        cropToSubject: Boolean = false
    ): Flow<BackendProgress> = flow {
        val apiKey = BuildConfig.PHOTOROOM_API_KEY.trim()
        if (!isPhotoroomApiKeyConfigured()) {
            emit(
                BackendProgress.Error(
                    "PHOTOROOM_API_KEY is not configured. Add it in the AI Studio Secrets panel, or switch to On-Device mode."
                )
            )
            return@flow
        }

        try {
            emit(BackendProgress.Uploading(15))

            val preparedBitmap = downscaleIfNeeded(input, MAX_PHOTOROOM_SIDE_PX)
            val usePng = preparedBitmap.hasAlpha()
            val mimeType = if (usePng) "image/png" else "image/jpeg"
            val fileName = if (usePng) "upload_image.png" else "upload_image.jpg"

            val stream = ByteArrayOutputStream()
            if (usePng) {
                preparedBitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            } else {
                preparedBitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
            }
            val byteArray = stream.toByteArray()

            emit(BackendProgress.Uploading(55))

            val multipartBuilder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "image_file",
                    fileName,
                    byteArray.toRequestBody(mimeType.toMediaTypeOrNull())
                )
                .addFormDataPart("format", "png")

            if (!bgColorHex.isNullOrBlank()) {
                multipartBuilder.addFormDataPart("bg_color", bgColorHex.removePrefix("#"))
            }
            if (cropToSubject) {
                multipartBuilder.addFormDataPart("crop", "true")
            }

            val requestBuilder = Request.Builder()
                .url(PHOTOROOM_SEGMENT_ENDPOINT)
                .addHeader("x-api-key", apiKey)
                .post(multipartBuilder.build())

            if (hdRemoval) {
                requestBuilder.addHeader("pr-hd-background-removal", "auto")
            }

            emit(BackendProgress.Uploading(100))
            emit(BackendProgress.Processing("Segmenting subject via Photoroom backend..."))

            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val rawErr = response.body?.string().orEmpty()
                    val detail = extractErrorMessage(rawErr)
                    val friendly = when (response.code) {
                        401, 403 -> "Invalid or unauthorized Photoroom API key (HTTP ${response.code})."
                        402, 429 -> "Photoroom API quota or rate limit exceeded (HTTP ${response.code})."
                        400 -> "Photoroom rejected this image (HTTP 400)${if (detail.isNotEmpty()) ": $detail" else "."}"
                        else -> "Photoroom API error (HTTP ${response.code})${if (detail.isNotEmpty()) ": $detail" else "."}"
                    }
                    emit(BackendProgress.Error(friendly))
                    return@flow
                }

                emit(BackendProgress.Downloading(60))
                val bytes = response.body?.bytes()
                if (bytes == null || bytes.isEmpty()) {
                    emit(BackendProgress.Error("Photoroom returned an empty image payload."))
                    return@flow
                }

                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (decoded == null) {
                    emit(BackendProgress.Error("Unable to decode PNG returned by Photoroom."))
                    return@flow
                }

                val finalBitmap = if (decoded.config != Bitmap.Config.ARGB_8888) {
                    decoded.copy(Bitmap.Config.ARGB_8888, true)
                } else {
                    decoded
                }

                emit(BackendProgress.Downloading(100))
                emit(BackendProgress.Success(finalBitmap))
            }
        } catch (e: IOException) {
            emit(BackendProgress.Error("Network error reaching Photoroom: ${e.localizedMessage ?: "Check internet connection"}"))
        } catch (e: Exception) {
            emit(BackendProgress.Error(e.localizedMessage ?: "Unexpected error calling Photoroom API"))
        }
    }.flowOn(Dispatchers.IO)

    private fun downscaleIfNeeded(bitmap: Bitmap, maxSide: Int): Bitmap {
        val maxDim = maxOf(bitmap.width, bitmap.height)
        if (maxDim <= maxSide) return bitmap
        val scale = maxSide.toFloat() / maxDim.toFloat()
        val newW = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val newH = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun extractErrorMessage(raw: String): String {
        if (raw.isBlank()) return ""
        return try {
            val json = JSONObject(raw)
            json.optString("detail").ifBlank {
                json.optString("message").ifBlank {
                    json.optString("error").ifBlank { raw.take(140) }
                }
            }
        } catch (_: Exception) {
            raw.take(140)
        }
    }

    private const val PHOTOROOM_EDIT_ENDPOINT = "https://image-api.photoroom.com/v2/edit"

    /**
     * Enhances, relights, or 4x-upscales a photo via Photoroom's official Image Editing API v2
     * (POST https://image-api.photoroom.com/v2/edit) with removeBackground=false.
     */
    fun enhanceImageCloud(
        context: Context,
        input: Bitmap,
        level: String,
        photoroomMode: String = "Auto Relight",
        upscaleSlowModel: Boolean = false
    ): Flow<BackendProgress> = flow {
        val apiKey = BuildConfig.PHOTOROOM_API_KEY.trim()
        if (!isPhotoroomApiKeyConfigured()) {
            emit(
                BackendProgress.Error(
                    "PHOTOROOM_API_KEY is not configured. Add it in the AI Studio Secrets panel, or switch to On-Device mode."
                )
            )
            return@flow
        }

        try {
            emit(BackendProgress.Uploading(15))

            val resolvedMode = when (photoroomMode) {
                "Auto Relight", "Color True", "Portrait Fix", "4x Upscale" -> photoroomMode
                else -> when (level) {
                    "Light" -> "Color True"
                    "Strong" -> "4x Upscale"
                    else -> "Auto Relight"
                }
            }

            val maxSide = when (resolvedMode) {
                "4x Upscale" -> if (upscaleSlowModel) 512 else 1000
                else -> 3500
            }
            val preparedBitmap = downscaleIfNeeded(input, maxSide)
            val usePng = preparedBitmap.hasAlpha()
            val mimeType = if (usePng) "image/png" else "image/jpeg"
            val fileName = if (usePng) "enhance_photo.png" else "enhance_photo.jpg"

            val stream = ByteArrayOutputStream()
            if (usePng) {
                preparedBitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            } else {
                preparedBitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)
            }
            val byteArray = stream.toByteArray()

            emit(BackendProgress.Uploading(55))

            val multipartBuilder = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "imageFile",
                    fileName,
                    byteArray.toRequestBody(mimeType.toMediaTypeOrNull())
                )
                .addFormDataPart("removeBackground", "false")
                .addFormDataPart("referenceBox", "originalImage")

            when (resolvedMode) {
                "Auto Relight" -> multipartBuilder.addFormDataPart("lighting.mode", "ai.auto")
                "Color True" -> multipartBuilder.addFormDataPart("lighting.mode", "ai.preserve-hue-and-saturation")
                "Portrait Fix" -> multipartBuilder.addFormDataPart("lighting.mode", "ai.optimize-portrait")
                "4x Upscale" -> multipartBuilder.addFormDataPart(
                    "upscale.mode",
                    if (upscaleSlowModel) "ai.slow" else "ai.fast"
                )
            }

            val request = Request.Builder()
                .url(PHOTOROOM_EDIT_ENDPOINT)
                .addHeader("x-api-key", apiKey)
                .post(multipartBuilder.build())
                .build()

            emit(BackendProgress.Uploading(100))
            val statusMessage = when (resolvedMode) {
                "4x Upscale" -> "Upscaling 4x on Photoroom AI..."
                "Portrait Fix" -> "Optimizing portrait lighting & detail..."
                else -> "Enhancing lighting & clarity via Photoroom..."
            }
            emit(BackendProgress.Processing(statusMessage))

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val rawErr = response.body?.string().orEmpty()
                    val detail = extractErrorMessage(rawErr)
                    val friendly = when (response.code) {
                        401, 403 -> "Invalid or unauthorized Photoroom API key (HTTP ${response.code})."
                        402, 429 -> "Photoroom API quota or Plus plan limit reached (HTTP ${response.code})."
                        400 -> "Photoroom rejected this image (HTTP 400)${if (detail.isNotEmpty()) ": $detail" else "."}"
                        else -> "Photoroom API error (HTTP ${response.code})${if (detail.isNotEmpty()) ": $detail" else "."}"
                    }
                    emit(BackendProgress.Error(friendly))
                    return@flow
                }

                emit(BackendProgress.Downloading(60))
                val bytes = response.body?.bytes()
                if (bytes == null || bytes.isEmpty()) {
                    emit(BackendProgress.Error("Photoroom returned an empty image payload."))
                    return@flow
                }

                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (decoded == null) {
                    emit(BackendProgress.Error("Unable to decode enhanced image returned by Photoroom."))
                    return@flow
                }

                val finalBitmap = if (decoded.config != Bitmap.Config.ARGB_8888) {
                    decoded.copy(Bitmap.Config.ARGB_8888, true)
                } else {
                    decoded
                }

                emit(BackendProgress.Downloading(100))
                emit(BackendProgress.Success(finalBitmap))
            }
        } catch (e: IOException) {
            emit(BackendProgress.Error("Network error reaching Photoroom: ${e.localizedMessage ?: "Check internet connection"}"))
        } catch (e: Exception) {
            emit(BackendProgress.Error(e.localizedMessage ?: "Unexpected error calling Photoroom API"))
        }
    }.flowOn(Dispatchers.IO)
}
