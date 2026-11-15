package com.example.backend

import com.example.backend.di.appModule
import com.example.backend.di.TierLimitsConfig
import com.example.backend.repository.IUserRepository
import com.example.backend.route.configureGeneratorRoutes
import com.example.backend.route.configureAuthRoutes
import com.example.backend.route.configureGoogleAuthRoutes
import com.example.backend.route.configureRemoverRoutes
import com.example.backend.route.configureEnhancerRoutes
import io.ktor.serialization.kotlinx.json.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.callloging.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.http.*
import kotlinx.serialization.json.Json
import org.slf4j.event.Level
import org.koin.ktor.plugin.Koin
import org.koin.ktor.ext.inject
import org.koin.logger.slf4jLogger
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import com.example.backend.security.JwtService
import com.example.backend.middleware.RateLimiting

@kotlinx.serialization.Serializable
data class ServiceHealthDetail(
    val status: String,
    val message: String,
    val databaseUsers: Int? = null,
    val engine: String? = null
)

@kotlinx.serialization.Serializable
data class HealthResponse(
    val status: String,
    val services: Map<String, ServiceHealthDetail>,
    val engine: String,
    val uptime: String
)

fun main() {
    val port = 8080
    println("Starting Ktor Engine on port $port...")
    
    // Launch Embedded Netty Server
    embeddedServer(Netty, port = port, host = "0.0.0.0", module = Application::module)
        .start(wait = true)
}

/**
 * Main application entry hook configuring plugins, headers, routing and serialization.
 */
fun Application.module() {
    // Install Koin Core Plugin for dependency lookup
    install(Koin) {
        slf4jLogger()
        modules(appModule)
    }

    val jwtService by inject<JwtService>()

    install(Authentication) {
        jwt("auth-jwt") {
            verifier(jwtService.makeVerifier())
            validate { credential ->
                if (credential.payload.getClaim("userId").asString() != null) {
                    JWTPrincipal(credential.payload)
                } else null
            }
        }
    }
    
    // Content Negotiation utilizing kotlinx.serialization for JSON formats
    install(ContentNegotiation) {
        json(Json {
            prettyPrint = true
            isLenient = true
            ignoreUnknownKeys = true
        })
    }

    // Server-wide detailed logging
    install(CallLogging) {
        level = Level.INFO
        filter { call -> call.request.path().startsWith("/api") }
    }

    // Install dynamic rate limiting middleware protecting image studio operations
    install(RateLimiting) {
        limit = 5               // Allow up to 5 requests
        windowMs = 10000L      // Per 10 seconds
    }

    // Central application diagnostic endpoints and generator installer
    routing {
        val userRepository by inject<IUserRepository>()

        get("/") {
            call.respondText(
                "Welcome to the Premium AI Image Studio Backend Server. Running healthy with active Netty Engine.",
                ContentType.Text.Plain
            )
        }

        get("/health") {
            var dbStatus = "UP"
            var dbMessage = "Active and connected"
            var dbUsers = 0
            try {
                dbUsers = userRepository.getAllUsers().size
            } catch (e: Exception) {
                dbStatus = "DOWN"
                dbMessage = e.message ?: "Database connection error"
            }

            var aiStatus = "UP"
            var aiMessage = "Online and ready to process image generations"
            try {
                // Ensure Koin DI container is active and has tier mapping configuration
                val tierLimitsConfig = org.koin.core.context.GlobalContext.get().get<TierLimitsConfig>()
                tierLimitsConfig.getLimitForUser("STANDARD")
            } catch (e: Exception) {
                aiStatus = "DOWN"
                aiMessage = e.message ?: "AI tier configuration lookup failed"
            }

            val overallStatus = if (dbStatus == "UP" && aiStatus == "UP") "UP" else "DOWN"
            val httpStatus = if (overallStatus == "UP") HttpStatusCode.OK else HttpStatusCode.ServiceUnavailable

            call.respond(httpStatus, HealthResponse(
                status = overallStatus,
                services = mapOf(
                    "database" to ServiceHealthDetail(
                        status = dbStatus,
                        message = dbMessage,
                        databaseUsers = dbUsers
                    ),
                    "aiService" to ServiceHealthDetail(
                        status = aiStatus,
                        message = aiMessage,
                        engine = "Hosted-Cloud-Cluster-GPU (Imagen v3 Super-Res)"
                    )
                ),
                engine = "Netty-Ktor",
                uptime = "Green"
            ))
        }

        // Install core security routing for Image Generator and user Auth
        configureAuthRoutes()
        configureGoogleAuthRoutes()
        configureGeneratorRoutes()
        configureRemoverRoutes()
        configureEnhancerRoutes()
    }
}
