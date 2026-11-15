package com.example.backend.route

import com.example.backend.repository.IUserRepository
import com.example.backend.repository.UserProfile
import com.example.backend.security.GoogleAuthService
import com.example.backend.security.JwtService
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import org.koin.ktor.ext.inject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.UUID

@Serializable
data class GoogleTokenSignInRequest(
    val idToken: String
)

/**
 * Installs routes for interactive callback exchange login loops and Google platform ID-token validation.
 */
fun Route.configureGoogleAuthRoutes() {
    val googleAuthService by inject<GoogleAuthService>()
    val userRepository by inject<IUserRepository>()
    val jwtService by inject<JwtService>()

    route("/api/v1/auth/google") {

        // 1. Google Interactive Redirect Builder for web login flows.
        get("/login") {
            val customRedirectUri = call.request.queryParameters["redirect_uri"] 
                ?: "http://localhost:8080/api/v1/auth/google/callback"
            
            val state = call.request.queryParameters["state"] ?: "state_passthrough"
            
            val googleAuthUrl = "https://accounts.google.com/o/oauth2/v2/auth?" + mapOf(
                "client_id" to googleAuthService.clientId,
                "redirect_uri" to customRedirectUri,
                "response_type" to "code",
                "scope" to "openid email profile",
                "state" to state,
                "access_type" to "offline",
                "prompt" to "select_account"
            ).map { (key, value) ->
                "${key}=${URLEncoder.encode(value, StandardCharsets.UTF_8.toString())}"
            }.joinToString("&")

            call.respondRedirect(googleAuthUrl)
        }

        // 2. Authorization Code Callback Processor
        get("/callback") {
            val code = call.request.queryParameters["code"]
            val error = call.request.queryParameters["error"]
            val state = call.request.queryParameters["state"]

            if (error != null) {
                call.respond(HttpStatusCode.BadRequest, ApiErrorResponse("OAUTH_ERROR", "Google OAuth returned error: $error"))
                return@get
            }

            if (code.isNullOrEmpty()) {
                call.respond(HttpStatusCode.BadRequest, ApiErrorResponse("MISSING_CODE", "Authorization code is missing from callback parameters."))
                return@get
            }

            // Swap temporary authorization code for active tokens
            val redirectUri = "http://localhost:8080/api/v1/auth/google/callback"
            val googleProfile = googleAuthService.exchangeCodeForProfile(code, redirectUri)
            if (googleProfile == null) {
                call.respond(HttpStatusCode.Unauthorized, ApiErrorResponse("OAUTH_EXCHANGE_FAILED", "Failed to swap auth code for Google user details."))
                return@get
            }

            // Resolve or create corresponding local UserProfile linked to the authenticated email
            val email = googleProfile.email.trim().lowercase()
            var localProfile = userRepository.getUserByEmail(email)

            if (localProfile == null) {
                val userId = "usr-" + UUID.randomUUID().toString().replace("-", "").take(12)
                val tierStr = "STANDARD"
                val apiKey = "sk-stan-" + UUID.randomUUID().toString().replace("-", "").take(8)

                val newProfile = UserProfile(
                    id = userId,
                    email = email,
                    name = googleProfile.name,
                    tier = tierStr,
                    apiKey = apiKey
                )

                val tempPassword = "goog-oauth-temp-pass-" + UUID.randomUUID().toString()
                val registered = userRepository.registerNewUserWithPassword(newProfile, tempPassword)
                if (!registered) {
                    call.respond(HttpStatusCode.InternalServerError, ApiErrorResponse("OAUTH_REGISTER_FAILED", "Could not register Google user details in the catalog."))
                    return@get
                }
                localProfile = newProfile
            }

            // Issue secure system JWT token for consistent session access across endpoints
            val jwtToken = jwtService.generateToken(localProfile.id, localProfile.email, localProfile.tier)

            // Render user-facing HTML containing verified profile payload and script callback bindings
            val htmlContent = """
                <!DOCTYPE html>
                <html>
                <head>
                    <title>OAuth Success</title>
                    <style>
                        body {
                            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
                            background-color: #0c0a09;
                            color: #f5f5f4;
                            display: flex;
                            align-items: center;
                            justify-content: center;
                            height: 100vh;
                            margin: 0;
                        }
                        .container {
                            background-color: #1c1917;
                            padding: 32px;
                            border-radius: 16px;
                            box-shadow: 0 10px 25px rgba(0,0,0,0.6);
                            text-align: center;
                            max-width: 440px;
                            border: 1px solid #292524;
                        }
                        h2 { color: #22c55e; margin-top: 0; font-weight: 600; }
                        p { font-size: 14px; color: #a8a29e; line-height: 1.6; }
                        .token-box {
                            background-color: #0c0a09;
                            padding: 14px;
                            border-radius: 8px;
                            font-family: "SFMono-Regular", Consolas, Menlo, monospace;
                            word-break: break-all;
                            color: #38bdf8;
                            font-size: 12px;
                            margin: 18px 0;
                            border: 1px solid #292524;
                            text-align: left;
                            max-height: 90px;
                            overflow-y: auto;
                        }
                        .btn {
                            background-color: #4f46e5;
                            color: white;
                            padding: 10px 24px;
                            border-radius: 8px;
                            text-decoration: none;
                            display: inline-block;
                            font-weight: 500;
                            margin-top: 12px;
                            transition: background 0.2s;
                        }
                        .btn:hover { background-color: #4338ca; }
                    </style>
                    <script>
                        try {
                            window.opener.postMessage({
                                status: "success",
                                token: "$jwtToken",
                                userId: "${localProfile.id}",
                                email: "${localProfile.email}",
                                name: "${localProfile.name}",
                                tier: "${localProfile.tier}",
                                apiKey: "${localProfile.apiKey}"
                            }, "*");
                        } catch(e) {}
                    </script>
                </head>
                <body>
                    <div class="container">
                        <h2>Authenticated Successfully</h2>
                        <p>Welcome, <strong>${localProfile.name}</strong>! Your identity was verified via Google.</p>
                        <div class="token-box">$jwtToken</div>
                        <p>You may now close this browser tab safety and return to the application engine.</p>
                        <a href="#" onclick="window.close()" class="btn">Close Window</a>
                    </div>
                </body>
                </html>
            """.trimIndent()

            call.respondText(htmlContent, ContentType.Text.Html, HttpStatusCode.OK)
        }

        // 3. Android/Native Client ID Token Login Exchange Endpoint
        post("/token") {
            val request = try {
                call.receive<GoogleTokenSignInRequest>()
            } catch (e: Exception) {
                call.respond(HttpStatusCode.BadRequest, ApiErrorResponse("BAD_REQUEST", "Invalid request body containing the Google idToken"))
                return@post
            }

            if (request.idToken.trim().isEmpty()) {
                call.respond(HttpStatusCode.UnprocessableEntity, ApiErrorResponse("VALIDATION_FAILED", "Google idToken cannot be empty"))
                return@post
            }

            // Verify Google cryptographic signature
            val googleProfile = googleAuthService.verifyIdToken(request.idToken)
            if (googleProfile == null) {
                call.respond(HttpStatusCode.Unauthorized, ApiErrorResponse("INVALID_OAUTH_TOKEN", "The provided Google ID Token is expired, invalid, or corrupted."))
                return@post
            }

            val email = googleProfile.email.trim().lowercase()
            var localProfile = userRepository.getUserByEmail(email)

            if (localProfile == null) {
                val userId = "usr-" + UUID.randomUUID().toString().replace("-", "").take(12)
                val tierStr = "STANDARD"
                val apiKey = "sk-stan-" + UUID.randomUUID().toString().replace("-", "").take(8)

                val newProfile = UserProfile(
                    id = userId,
                    email = email,
                    name = googleProfile.name,
                    tier = tierStr,
                    apiKey = apiKey
                )

                val tempPassword = "goog-oauth-temp-pass-" + UUID.randomUUID().toString()
                val registered = userRepository.registerNewUserWithPassword(newProfile, tempPassword)
                if (!registered) {
                    call.respond(HttpStatusCode.InternalServerError, ApiErrorResponse("OAUTH_REGISTER_FAILED", "Failed to auto-register new Google user credentials."))
                    return@post
                }
                localProfile = newProfile
            }

            // Issue session JWT
            val jwtToken = jwtService.generateToken(localProfile.id, localProfile.email, localProfile.tier)
            call.respond(HttpStatusCode.OK, AuthResponse(
                token = jwtToken,
                userId = localProfile.id,
                email = localProfile.email,
                name = localProfile.name,
                tier = localProfile.tier,
                apiKey = localProfile.apiKey
            ))
        }
    }
}
