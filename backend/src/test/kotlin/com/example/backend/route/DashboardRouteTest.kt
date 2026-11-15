package com.example.backend.route

import com.example.backend.service.MetricsService
import com.example.backend.service.IMetricsService
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.*
import org.koin.dsl.module
import org.koin.ktor.plugin.Koin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DashboardRouteTest {

    @Test
    fun testMetricsServiceInIsolation() {
        val service = MetricsService()
        assertEquals(0, service.getMetrics().totalRequests)
        assertEquals(0, service.getMetrics().successfulGenerations)
        assertEquals(0, service.getMetrics().failedGenerations)

        // Record successes
        service.recordSuccess(200L)
        service.recordSuccess(400L)

        val metrics = service.getMetrics()
        assertEquals(2, metrics.totalRequests)
        assertEquals(2, metrics.successfulGenerations)
        assertEquals(0, metrics.failedGenerations)
        assertEquals(300.0, metrics.averageLatencyMs)
        assertEquals(200L, metrics.minLatencyMs)
        assertEquals(400L, metrics.maxLatencyMs)
        assertEquals(400L, metrics.lastLatencyMs)

        // Record a series of failures
        service.recordFailure("BAD_REQUEST")
        service.recordFailure("QUOTA_EXCEEDED")
        service.recordFailure("BAD_REQUEST")

        val updatedMetrics = service.getMetrics()
        assertEquals(5, updatedMetrics.totalRequests)
        assertEquals(2, updatedMetrics.successfulGenerations)
        assertEquals(3, updatedMetrics.failedGenerations)
        assertEquals(2L, updatedMetrics.failureCountByErrorCode["BAD_REQUEST"])
        assertEquals(1L, updatedMetrics.failureCountByErrorCode["QUOTA_EXCEEDED"])
    }

    @Test
    fun testDashboardRouteReturnsCorrectMetrics() = testApplication {
        val testMetricsService = MetricsService()
        testMetricsService.recordSuccess(150L)
        testMetricsService.recordFailure("UNPROCESSABLE_PROMPT")

        application {
            install(ContentNegotiation) {
                json()
            }

            install(Koin) {
                modules(module {
                    single<IMetricsService> { testMetricsService }
                })
            }

            routing {
                route("/api/v1/generator") {
                    get("/dashboard") {
                        val metrics = testMetricsService.getMetrics()
                        call.respond(HttpStatusCode.OK, metrics)
                    }
                }
            }
        }

        val response = client.get("/api/v1/generator/dashboard")
        assertEquals(HttpStatusCode.OK, response.status)

        val json = Json.parseToJsonElement(response.bodyAsText()).jsonObject
        assertEquals(2L, json["totalRequests"]?.jsonPrimitive?.long)
        assertEquals(1L, json["successfulGenerations"]?.jsonPrimitive?.long)
        assertEquals(1L, json["failedGenerations"]?.jsonPrimitive?.long)
        assertEquals(150.0, json["averageLatencyMs"]?.jsonPrimitive?.double)

        val failureCounts = json["failureCountByErrorCode"]?.jsonObject
        assertEquals(1L, failureCounts?.get("UNPROCESSABLE_PROMPT")?.jsonPrimitive?.long)
    }
}
