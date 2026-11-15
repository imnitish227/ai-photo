package com.example.backend.route

import com.example.backend.repository.IUserRepository
import com.example.backend.repository.UserProfile
import com.example.backend.security.JwtService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import org.koin.ktor.ext.inject
import java.util.UUID

@Serializable
data class UserRegisterRequest(
    val email: String,
    val name: String,
    val password: String,
    val tier: String? = "STANDARD"
)

@Serializable
data class UserLoginRequest(
    val email: String,
    val password: String
)

@Serializable
data class AuthResponse(
    val token: String,
    val userId: String,
    val email: String,
    val name: String,
    val tier: String,
    val apiKey: String
)

/**
 * Installs standard user authentication registration and login routes.
 */
fun Route.configureAuthRoutes() {
    val userRepository by inject<IUserRepository>()
    val jwtService by inject<JwtService>()

    route("/api/v1/auth") {
        
        post("/register") {
            val request = try {
                call.receive<UserRegisterRequest>()
            } catch (e: Exception) {
                call.respond(HttpStatusCode.BadRequest, ApiErrorResponse("BAD_REQUEST", "Invalid request body"))
                return@post
            }

            if (request.email.trim().isEmpty() || request.password.trim().isEmpty() || request.name.trim().isEmpty()) {
                call.respond(HttpStatusCode.UnprocessableEntity, ApiErrorResponse("VALIDATION_FAILED", "Email, name, and password are required"))
                return@post
            }

            val existing = userRepository.getUserByEmail(request.email)
            if (existing != null) {
                call.respond(HttpStatusCode.Conflict, ApiErrorResponse("EMAIL_ALREADY_EXISTS", "User with this email is already registered"))
                return@post
            }

            val userId = "usr-" + UUID.randomUUID().toString().replace("-", "").take(12)
            val tierStr = (request.tier ?: "STANDARD").uppercase()
            val apiKey = "sk-${tierStr.lowercase().take(4)}-" + UUID.randomUUID().toString().replace("-", "").take(8)
            
            val profile = UserProfile(
                id = userId,
                email = request.email,
                name = request.name,
                tier = tierStr,
                apiKey = apiKey
            )

            val success = userRepository.registerNewUserWithPassword(profile, request.password)
            if (success) {
                val token = jwtService.generateToken(userId, profile.email, profile.tier)
                call.respond(HttpStatusCode.Created, AuthResponse(
                    token = token,
                    userId = userId,
                    email = profile.email,
                    name = profile.name,
                    tier = profile.tier,
                    apiKey = apiKey
                ))
            } else {
                call.respond(HttpStatusCode.InternalServerError, ApiErrorResponse("REGISTRATION_FAILED", "Failed to register user to the database"))
            }
        }

        post("/login") {
            val request = try {
                call.receive<UserLoginRequest>()
            } catch (e: Exception) {
                call.respond(HttpStatusCode.BadRequest, ApiErrorResponse("BAD_REQUEST", "Invalid request body"))
                return@post
            }

            val profile = userRepository.verifyPassword(request.email, request.password)
            if (profile == null) {
                call.respond(HttpStatusCode.Unauthorized, ApiErrorResponse("INVALID_CREDENTIALS", "Incorrect email or password"))
                return@post
            }

            val token = jwtService.generateToken(profile.id, profile.email, profile.tier)
            call.respond(HttpStatusCode.OK, AuthResponse(
                token = token,
                userId = profile.id,
                email = profile.email,
                name = profile.name,
                tier = profile.tier,
                apiKey = profile.apiKey
            ))
        }

        // Authenticated profile route to verify the current active JWT token
        authenticate("auth-jwt") {
            get("/profile") {
                val principal = call.principal<JWTPrincipal>()
                if (principal == null) {
                    call.respond(HttpStatusCode.Unauthorized, ApiErrorResponse("UNAUTHORIZED", "Missing login session"))
                    return@get
                }

                val userId = principal.payload.getClaim("userId").asString()
                val profile = userRepository.getUserById(userId)
                if (profile == null) {
                    call.respond(HttpStatusCode.NotFound, ApiErrorResponse("USER_NOT_FOUND", "Profile could not be resolved from DB with active token"))
                    return@get
                }

                call.respond(HttpStatusCode.OK, profile)
            }
        }
    }
}
