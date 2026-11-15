package com.example.backend.middleware

import io.ktor.server.application.*
import io.ktor.server.response.*
import io.ktor.server.request.*
import io.ktor.http.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.util.*
import com.example.backend.route.ApiErrorResponse
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe sliding window client request tracker.
 */
class ClientRequestTracker(val limit: Int, val windowMs: Long) {
    private val requests = mutableListOf<Long>()

    @Synchronized
    fun isAllowed(now: Long = System.currentTimeMillis()): Boolean {
        val cutoff = now - windowMs
        requests.removeIf { it < cutoff }

        return if (requests.size < limit) {
            requests.add(now)
            true
        } else {
            false
        }
    }

    @Synchronized
    fun getRemaining(now: Long = System.currentTimeMillis()): Int {
        val cutoff = now - windowMs
        requests.removeIf { it < cutoff }
        return (limit - requests.size).coerceAtLeast(0)
    }
}

/**
 * Configuration parameters for rate limiting.
 */
class RateLimitingConfiguration {
    var limit: Int = 10                  // Default: 10 requests
    var windowMs: Long = 10000L          // Default: per 10 seconds (10,000 ms)
}

/**
 * Custom Ktor plugin implementing highly responsive rate-limiting middleware.
 * Features:
 * - Session-aware: targets specific JWT Principal sessions or API key headers.
 * - Dynamic fallback: locks down unauthenticated / guest endpoints via IP tracking.
 * - Non-blocking pipeline termination: prevents downstream processing of blocked requests.
 */
class RateLimiting(val limit: Int, val windowMs: Long) {
    private val trackers = ConcurrentHashMap<String, ClientRequestTracker>()

    fun getTracker(clientKey: String): ClientRequestTracker {
        return trackers.computeIfAbsent(clientKey) { ClientRequestTracker(limit, windowMs) }
    }

    companion object Plugin : BaseApplicationPlugin<Application, RateLimitingConfiguration, RateLimiting> {
        override val key = AttributeKey<RateLimiting>("RateLimiting")

        override fun install(pipeline: Application, configure: RateLimitingConfiguration.() -> Unit): RateLimiting {
            val config = RateLimitingConfiguration().apply(configure)
            val plugin = RateLimiting(config.limit, config.windowMs)

            pipeline.intercept(ApplicationCallPipeline.Plugins) {
                // Rate limits target ONLY image generation/stats and related endpoints to prevent abuse
                if (call.request.path().startsWith("/api/v1/generator")) {
                    
                    // 1. Identify Client Session securely
                    val principal = call.principal<JWTPrincipal>()
                    val clientKey = if (principal != null) {
                        val userId = principal.payload.getClaim("userId").asString()
                        "user-$userId"
                    } else {
                        val authHeader = call.request.headers["Authorization"]
                        val apiKeyHeader = call.request.headers["X-API-Key"]
                        val secureKey = when {
                            apiKeyHeader != null -> apiKeyHeader.trim()
                            authHeader != null && authHeader.startsWith("Bearer ") -> authHeader.removePrefix("Bearer ").trim()
                            else -> null
                        }
                        if (secureKey != null) {
                            "key-$secureKey"
                        } else {
                            // Fallback to IP address tracking
                            call.request.local.remoteHost
                        }
                    }

                    // 2. Perform Tracker Evaluation
                    val tracker = plugin.getTracker(clientKey)
                    val now = System.currentTimeMillis()
                    if (!tracker.isAllowed(now)) {
                        val clientIp = call.request.local.remoteHost
                        try {
                            val errorLogService = org.koin.core.context.GlobalContext.get().get<com.example.backend.service.IErrorLoggingService>()
                            val userId = if (principal != null) principal.payload.getClaim("userId").asString() else null
                            errorLogService.recordError(
                                userId = userId,
                                errorCode = "RATE_LIMIT_EXCEEDED",
                                errorMessage = "Client exceeded requested bandwidth limit of ${plugin.limit} per ${plugin.windowMs / 1000}s.",
                                clientIp = clientIp
                            )
                        } catch (e: Exception) {
                            // non-blocking fallback
                        }

                        call.respond(
                            HttpStatusCode.TooManyRequests,
                            ApiErrorResponse(
                                errorCode = "RATE_LIMIT_EXCEEDED",
                                message = "Rate limit exceeded. Please wait a moment before trying again. Configured limit: ${plugin.limit} requests per ${plugin.windowMs / 1000} seconds."
                            )
                        )
                        finish() // Prevent down-stream router handlers from executing
                    }
                }
            }

            return plugin
        }
    }
}
