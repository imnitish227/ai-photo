package com.example.backend.route

import com.example.backend.service.ImageEnhancerService
import com.example.backend.service.IImageEnhancerService
import io.ktor.client.request.*
import io.ktor.client.request.forms.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class EnhancerRouteTest {

    private fun createSamplePngBytes(width: Int = 10, height: Int = 10, primaryColor: Color = Color.RED): ByteArray {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        graphics.color = primaryColor
        graphics.fillRect(0, 0, width, height)
        graphics.dispose()

        val outputStream = ByteArrayOutputStream()
        ImageIO.write(image, "png", outputStream)
        return outputStream.toByteArray()
    }

    @Test
    fun testImageEnhancerServiceUpscalesCorrectly() {
        val service = ImageEnhancerService()
        val originalBytes = createSamplePngBytes(8, 8)
        
        val processedBytes = service.enhanceImage(originalBytes, "Medium")
        assertNotNull(processedBytes)
        assertTrue(processedBytes.isNotEmpty())

        val processedImage = ImageIO.read(processedBytes.inputStream())
        assertNotNull(processedImage)
        // Verify 2x super-resolution upscaling logic (8 * 2 = 16)
        assertEquals(16, processedImage.width)
        assertEquals(16, processedImage.height)
    }

    @Test
    fun testEnhanceImageEndpointSucceeds() = testApplication {
        application {
            install(Koin) {
                modules(module {
                    single<IImageEnhancerService> { ImageEnhancerService() }
                })
            }

            routing {
                configureEnhancerRoutes()
            }
        }

        val sampleImageBytes = createSamplePngBytes(8, 8)

        val response = client.post("/api/v1/enhancer/enhance-image") {
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("image", sampleImageBytes, Headers.build {
                            append(HttpHeaders.ContentType, "image/png")
                            append(HttpHeaders.ContentDisposition, "filename=\"test_photo.png\"")
                        })
                        append("level", "Strong")
                    }
                )
            )
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(ContentType.Image.PNG, response.contentType())
        
        val bodyBytes = response.readBytes()
        val responseImage = ImageIO.read(bodyBytes.inputStream())
        assertEquals(16, responseImage.width)
        assertEquals(16, responseImage.height)
    }
}
