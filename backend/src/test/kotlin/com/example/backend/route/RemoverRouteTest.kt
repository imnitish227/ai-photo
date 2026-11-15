package com.example.backend.route

import com.example.backend.service.BackgroundRemoverService
import com.example.backend.service.IBackgroundRemoverService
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

class RemoverRouteTest {

    private fun createSamplePngBytes(width: Int = 10, height: Int = 10, primaryColor: Color = Color.BLUE): ByteArray {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val graphics = image.createGraphics()
        graphics.color = primaryColor
        graphics.fillRect(0, 0, width, height)
        
        // Put a white dot in the center representing foreground
        image.setRGB(width / 2, height / 2, Color.WHITE.rgb)
        graphics.dispose()

        val outputStream = ByteArrayOutputStream()
        ImageIO.write(image, "png", outputStream)
        return outputStream.toByteArray()
    }

    @Test
    fun testBackgroundRemoverServiceDirectly() {
        val service = BackgroundRemoverService()
        val originalBytes = createSamplePngBytes()
        
        val processedBytes = service.removeBackground(originalBytes)
        assertNotNull(processedBytes)
        assertTrue(processedBytes.isNotEmpty())
    }

    @Test
    fun testRemoveBackgroundEndpointSucceeds() = testApplication {
        application {
            install(Koin) {
                modules(module {
                    single<IBackgroundRemoverService> { BackgroundRemoverService() }
                })
            }

            routing {
                configureRemoverRoutes()
            }
        }

        val sampleImageBytes = createSamplePngBytes()

        val response = client.post("/api/v1/remover/remove-background") {
            setBody(
                MultiPartFormDataContent(
                    formData {
                        append("image", sampleImageBytes, Headers.build {
                            append(HttpHeaders.ContentType, "image/png")
                            append(HttpHeaders.ContentDisposition, "filename=\"test_image.png\"")
                        })
                    }
                )
            )
        }

        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals(ContentType.Image.PNG, response.contentType())
        assertTrue(response.readBytes().isNotEmpty())
    }
}
