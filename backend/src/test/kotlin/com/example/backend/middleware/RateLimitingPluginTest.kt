package com.example.backend.middleware

import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import org.koin.ktor.plugin.Koin
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import com.example.backend.service.IErrorLoggingService
import com.example.backend.repository.ErrorLogDto

class RateLimitingPluginTest {

    private val testErrorLogService = object : IErrorLoggingService {
        override suspend fun recordError(
            userId: String?,
            errorCode: String,
            errorMessage: String,
            requestPrompt: String?,
            requestStyle: String?,
            clientIp: String?
        ): ErrorLogDto {
            return ErrorLogDto(
                userId = userId,
                errorCode = errorCode,
                errorMessage = errorMessage,
                requestPrompt = requestPrompt,
                requestStyle = requestStyle,
                clientIp = clientIp,
                timestamp = System.currentTimeMillis()
            )
        }

        override suspend fun getRecentErrors(limit: Int): List<ErrorLogDto> = emptyList()
        override suspend fun clearHistory(): Boolean = true
    }

    @Test
    fun testRateLimitingBlocksExcessiveRequestsOnGeneratorPath() = testApplication {
        application {
            install(ContentNegotiation) {
                json()
            }

            install(Koin) {
                modules(module {
                    single<IErrorLoggingService> { testErrorLogService }
                })
            }

            install(RateLimiting) {
                limit = 2
                windowMs = 5000L
            }

            routing {
                get("/api/v1/generator/test") {
                    call.respondText("SUCCESS")
                }
                get("/api/v1/other") {
                    call.respondText("ALWAYS_ALLOWED")
                }
            }
        }

        // First request to generator endpoint (1/2 allowed)
        val response1 = client.get("/api/v1/generator/test")
        assertEquals(HttpStatusCode.OK, response1.status)
        assertEquals("SUCCESS", response1.bodyAsText())

        // Second request to generator endpoint (2/2 allowed)
        val response2 = client.get("/api/v1/generator/test")
        assertEquals(HttpStatusCode.OK, response2.status)
        assertEquals("SUCCESS", response2.bodyAsText())

        // Third request exceeds standard capacity -> should be blocked with TooManyRequests
        val response3 = client.get("/api/v1/generator/test")
        assertEquals(HttpStatusCode.TooManyRequests, response3.status)
        assertTrue(response3.bodyAsText().contains("RATE_LIMIT_EXCEEDED"), "Response should mention exceed error")

        // Requests targeting non-monitored routes must be completely unaffected
        val responseOther = client.get("/api/v1/other")
        assertEquals(HttpStatusCode.OK, responseOther.status)
        assertEquals("ALWAYS_ALLOWED", responseOther.bodyAsText())
    }
}
