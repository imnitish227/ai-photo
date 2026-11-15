package com.example.backend.route

import com.example.backend.service.IImageEnhancerService
import io.ktor.http.*
import io.ktor.http.content.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.koin.ktor.ext.inject

/**
 * Configure routes for intelligent super-resolution upscaling and detailing.
 */
fun Route.configureEnhancerRoutes() {
    val imageEnhancerService by inject<IImageEnhancerService>()

    route("/api/v1/enhancer") {
        post("/enhance-image") {
            try {
                val multipart = call.receiveMultipart()
                var fileBytes: ByteArray? = null
                var level = "Medium"

                multipart.forEachPart { part ->
                    when (part) {
                        is PartData.FileItem -> {
                            fileBytes = part.streamProvider().readBytes()
                        }
                        is PartData.FormItem -> {
                            if (part.name == "level") {
                                level = part.value
                            }
                        }
                        else -> {}
                    }
                    part.dispose()
                }

                if (fileBytes == null || fileBytes!!.isEmpty()) {
                    call.respond(HttpStatusCode.BadRequest, "No image file provided in multipart boundary")
                    return@post
                }

                // Apply our detail-preserving 2x super-resolution upscaling algorithm
                val outputBytes = imageEnhancerService.enhanceImage(fileBytes!!, level)

                call.respondBytes(outputBytes, ContentType.Image.PNG, HttpStatusCode.OK)

            } catch (e: Exception) {
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, e.message ?: "Failed to process image super-resolution upscaling")
            }
        }
    }
}
