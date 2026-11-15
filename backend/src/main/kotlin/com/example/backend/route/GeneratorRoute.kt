package com.example.backend.route

import com.example.backend.di.TierLimitsConfig
import com.example.backend.repository.IUserRepository
import com.example.backend.storage.IUsageLimitStorage
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import org.koin.ktor.ext.inject
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import java.util.UUID

// Request Payload Model for the Image Generator tool
@Serializable
data class ImageGenerationRequest(
    val prompt: String,
    val style: String? = "Realistic",
    val aspectRatio: String? = "1:1",
    val numberOfVariations: Int? = 1
)

// Success JSON Response payload
@Serializable
data class ImageGenerationResponse(
    val status: String,
    val imageId: String,
    val prompt: String,
    val style: String,
    val aspectRatio: String,
    val processingEngine: String,
    val mockUrl: String,
    val usesThisDailyCycle: Int,
    val maxDailyAllotment: Int,
    val usesRemaining: Int
)

// Standard JSON Error structure
@Serializable
data class ApiErrorResponse(
    val errorCode: String,
    val message: String,
    val tier: String? = null,
    val currentUsage: Int? = null,
    val maximumQuota: Int? = null
)

/**
 * Installs routing architectures that securely process incoming generator payloads.
 * Utilizes the enterprise injection locator.
 */
fun Route.configureGeneratorRoutes() {
    
    val userRepository by inject<IUserRepository>()
    val usageLimitStorage by inject<IUsageLimitStorage>()
    val tierLimitsConfig by inject<TierLimitsConfig>()
    val errorLoggingService by inject<com.example.backend.service.IErrorLoggingService>()
    val metricsService by inject<com.example.backend.service.IMetricsService>()

    authenticate("auth-jwt", optional = true) {
        route("/api/v1/generator") {
            
            post("/generate") {
                val startTime = System.currentTimeMillis()
                val clientIp = call.request.local.remoteHost
                var resolvedUserId: String? = null
                var requestBody: ImageGenerationRequest? = null

                try {
                    // 1. Resolve user profile: First from JWT Principal, then fallback to API key header/credentials
                    val principal = call.principal<JWTPrincipal>()
                    val userProfile = if (principal != null) {
                        val userId = principal.payload.getClaim("userId").asString()
                        userRepository.getUserById(userId)
                    } else {
                        val authHeader = call.request.headers["Authorization"]
                        val apiKeyHeader = call.request.headers["X-API-Key"]
                        val secureKey = when {
                            apiKeyHeader != null -> apiKeyHeader.trim()
                            authHeader != null && authHeader.startsWith("Bearer ") -> authHeader.removePrefix("Bearer ").trim()
                            else -> null
                        }
                        if (secureKey != null) {
                            userRepository.getUserByApiKey(secureKey)
                        } else null
                    }

                    if (userProfile == null) {
                        metricsService.recordFailure("MISSING_OR_INVALID_CREDENTIALS")
                        errorLoggingService.recordError(
                            userId = null,
                            errorCode = "MISSING_OR_INVALID_CREDENTIALS",
                            errorMessage = "Unauthorized: please provide a valid JWT bearer token or X-API-Key.",
                            clientIp = clientIp
                        )
                        call.respond(
                            HttpStatusCode.Unauthorized, 
                            ApiErrorResponse("MISSING_OR_INVALID_CREDENTIALS", "Unauthorized: please provide a valid JWT bearer token or X-API-Key.")
                        )
                        return@post
                    }

                    resolvedUserId = userProfile.id

                    // 2. Parse input payload
                    requestBody = try {
                        call.receive<ImageGenerationRequest>()
                    } catch (e: Exception) {
                        metricsService.recordFailure("BAD_REQUEST")
                        errorLoggingService.recordError(
                            userId = resolvedUserId,
                            errorCode = "BAD_REQUEST",
                            errorMessage = "Failed to deserialize generation payload: ${e.message}",
                            clientIp = clientIp
                        )
                        call.respond(
                            HttpStatusCode.BadRequest,
                            ApiErrorResponse("BAD_REQUEST", "Failed to deserialize generation payload: ${e.message}")
                        )
                        return@post
                    }

                    if (requestBody.prompt.trim().isEmpty()) {
                        metricsService.recordFailure("UNPROCESSABLE_PROMPT")
                        errorLoggingService.recordError(
                            userId = resolvedUserId,
                            errorCode = "UNPROCESSABLE_PROMPT",
                            errorMessage = "Prompt content cannot be empty.",
                            requestPrompt = requestBody.prompt,
                            requestStyle = requestBody.style,
                            clientIp = clientIp
                        )
                        call.respond(
                            HttpStatusCode.UnprocessableEntity,
                            ApiErrorResponse("UNPROCESSABLE_PROMPT", "Prompt content cannot be empty.")
                        )
                        return@post
                    }

                    // 3. Rate and daily allotment limit constraints checks linked to session
                    val userTier = userProfile.tier.uppercase()
                    val maxQuota = userProfile.dailyLimitOverride ?: tierLimitsConfig.getLimitForUser(userTier)
                    
                    val isWithinLimits = usageLimitStorage.checkAndIncrementUsage(userProfile.id, maxQuota)
                    val currentUsage = usageLimitStorage.getUsageCount(userProfile.id)

                    if (!isWithinLimits) {
                        metricsService.recordFailure("QUOTA_EXCEEDED")
                        errorLoggingService.recordError(
                            userId = resolvedUserId,
                            errorCode = "QUOTA_EXCEEDED",
                            errorMessage = "Custom daily generation quota ($maxQuota) exceeded for $userTier tier. Upgrade your account or request limits override.",
                            requestPrompt = requestBody.prompt,
                            requestStyle = requestBody.style,
                            clientIp = clientIp
                        )
                        call.respond(
                            HttpStatusCode.TooManyRequests,
                            ApiErrorResponse(
                                errorCode = "QUOTA_EXCEEDED",
                                message = "Custom daily generation quota ($maxQuota) exceeded for $userTier tier. Upgrade your account or request limits override.",
                                tier = userTier,
                                currentUsage = currentUsage,
                                maximumQuota = maxQuota
                            )
                        )
                        return@post
                    }

                    // Simulate GPU latency delay for standard/premium inference
                    kotlinx.coroutines.delay(kotlin.random.Random.nextLong(150, 450))

                    // 4. Successful Processing Model Generation (Realistic Cloud Engine response)
                    val generatedId = "img_" + UUID.randomUUID().toString().replace("-", "").take(12)
                    val mockImageUrl = "https://images.aistudio.com/generated/$generatedId.png"

                    val successPayload = ImageGenerationResponse(
                        status = "success",
                        imageId = generatedId,
                        prompt = requestBody.prompt,
                        style = requestBody.style ?: "Realistic",
                        aspectRatio = requestBody.aspectRatio ?: "1:1",
                        processingEngine = "Hosted-Cloud-Cluster-GPU (Imagen v3 Super-Res)",
                        mockUrl = mockImageUrl,
                        usesThisDailyCycle = currentUsage,
                        maxDailyAllotment = maxQuota,
                        usesRemaining = (maxQuota - currentUsage).coerceAtLeast(0)
                    )

                    val latencyMs = System.currentTimeMillis() - startTime
                    metricsService.recordSuccess(latencyMs)

                    call.respond(HttpStatusCode.OK, successPayload)

                } catch (uncaughtEx: Exception) {
                    metricsService.recordFailure("SERVER_ERROR")
                    errorLoggingService.recordError(
                        userId = resolvedUserId,
                        errorCode = "SERVER_ERROR",
                        errorMessage = "Uncaught server error: ${uncaughtEx.message}",
                        requestPrompt = requestBody?.prompt,
                        requestStyle = requestBody?.style,
                        clientIp = clientIp
                    )
                    call.respond(
                        HttpStatusCode.InternalServerError,
                        ApiErrorResponse("SERVER_ERROR", "An unexpected runtime error occurred on the generative cluster.")
                    )
                }
            }

            // Endpoint to fetch current stats of the authenticated user
            get("/stats") {
                val principal = call.principal<JWTPrincipal>()
                val userProfile = if (principal != null) {
                    val userId = principal.payload.getClaim("userId").asString()
                    userRepository.getUserById(userId)
                } else {
                    val authHeader = call.request.headers["Authorization"]
                    val apiKeyHeader = call.request.headers["X-API-Key"]
                    val secureKey = apiKeyHeader ?: authHeader?.removePrefix("Bearer ")?.trim()
                    if (secureKey != null) {
                        userRepository.getUserByApiKey(secureKey)
                    } else null
                }

                if (userProfile == null) {
                    call.respond(HttpStatusCode.Unauthorized, ApiErrorResponse("UNAUTHORIZED", "Credentials required."))
                    return@get
                }

                val maxQuota = userProfile.dailyLimitOverride ?: tierLimitsConfig.getLimitForUser(userProfile.tier)
                val currentUsage = usageLimitStorage.getUsageCount(userProfile.id)

                call.respond(HttpStatusCode.OK, mapOf(
                    "user" to userProfile.name,
                    "email" to userProfile.email,
                    "tier" to userProfile.tier,
                    "dailyQuota" to maxQuota,
                    "usedToday" to currentUsage,
                    "remaining" to (maxQuota - currentUsage).coerceAtLeast(0)
                ))
            }

            // Endpoint to monitor failed requests
            get("/error-logs") {
                val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 50
                val errors = errorLoggingService.getRecentErrors(limit)
                call.respond(HttpStatusCode.OK, errors)
            }

            // Endpoint to clear failed request logs
            post("/error-logs/clear") {
                val success = errorLoggingService.clearHistory()
                call.respond(HttpStatusCode.OK, mapOf("status" to if (success) "cleared" else "failed"))
            }

            // Endpoint to surface real-time AI latency and successful/failed generation counts
            get("/dashboard") {
                val metrics = metricsService.getMetrics()
                call.respond(HttpStatusCode.OK, metrics)
            }
        }
    }
}
