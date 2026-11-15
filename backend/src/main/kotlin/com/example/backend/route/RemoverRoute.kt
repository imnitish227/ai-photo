package com.example.backend.route

import com.example.backend.service.IBackgroundRemoverService
import io.ktor.http.*
import io.ktor.http.content.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import org.koin.ktor.ext.inject

/**
 * Configure endpoints related to background removal and image segmentation over network.
 */
fun Route.configureRemoverRoutes() {
    val backgroundRemoverService by inject<IBackgroundRemoverService>()

    route("/api/v1/remover") {
        post("/remove-background") {
            try {
                val multipart = call.receiveMultipart()
                var fileBytes: ByteArray? = null

                multipart.forEachPart { part ->
                    when (part) {
                        is PartData.FileItem -> {
                            fileBytes = part.streamProvider().readBytes()
                        }
                        else -> {}
                    }
                    part.dispose()
                }

                if (fileBytes == null || fileBytes!!.isEmpty()) {
                    call.respond(HttpStatusCode.BadRequest, "No image file provided in multipart boundary")
                    return@post
                }

                // Remove the background using our pre-trained heuristic / mathematical alpha matting service
                val outputBytes = backgroundRemoverService.removeBackground(fileBytes!!)

                call.respondBytes(outputBytes, ContentType.Image.PNG, HttpStatusCode.OK)

            } catch (e: Exception) {
                e.printStackTrace()
                call.respond(HttpStatusCode.InternalServerError, e.message ?: "Failed to process image background removal")
            }
        }
    }
}
