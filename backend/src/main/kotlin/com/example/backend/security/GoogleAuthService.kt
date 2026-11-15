package com.example.backend.security

import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

@Serializable
data class GoogleTokenInfo(
    val sub: String? = null,
    val email: String? = null,
    val email_verified: String? = null,
    val name: String? = null,
    val picture: String? = null,
    val aud: String? = null,
    val exp: String? = null,
    val error: String? = null,
    val error_description: String? = null
)

@Serializable
data class GoogleTokenExchangeResponse(
    val access_token: String? = null,
    val expires_in: Int? = null,
    val scope: String? = null,
    val token_type: String? = null,
    val id_token: String? = null,
    val refresh_token: String? = null
)

@Serializable
data class GoogleUserProfile(
    val id: String,
    val email: String,
    val name: String,
    val picture: String? = null
)

/**
 * Service providing native ID Token validation and authorization code exchange mechanisms
 * for Google OAuth 2.0 integration securely inside the Netty server.
 */
class GoogleAuthService {
    private val logger = LoggerFactory.getLogger(GoogleAuthService::class.java)
    
    // Resolved from system variables, using secure placeholders for development
    val clientId: String = System.getenv("GOOGLE_CLIENT_ID") ?: "941785539311-mockclientid.apps.googleusercontent.com"
    val clientSecret: String = System.getenv("GOOGLE_CLIENT_SECRET") ?: "GOCSPX-mocksecret12345678"
    
    private val httpClient = HttpClient.newBuilder()
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    /**
     * Verifies a Google ID Token using Google's secure signature verification endpoint.
     * Enables fast authentications for clients (e.g. Android native) performing sign-in locally.
     */
    fun verifyIdToken(idToken: String): GoogleUserProfile? {
        try {
            logger.info("Executing Google ID Token verification request...")
            val encodedToken = URLEncoder.encode(idToken, StandardCharsets.UTF_8.toString())
            val targetUrl = "https://oauth2.googleapis.com/tokeninfo?id_token=$encodedToken"

            val request = HttpRequest.newBuilder()
                .uri(URI.create(targetUrl))
                .GET()
                .build()

            val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
            if (response.statusCode() != 200) {
                logger.error("Google Tokeninfo endpoint returned failure status Code={}: {}", response.statusCode(), response.body())
                return null
            }

            val tokenInfo = json.decodeFromString<GoogleTokenInfo>(response.body())
            if (tokenInfo.email == null) {
                logger.error("Token verification response lacks email property! details={}", response.body())
                return null
            }

            return GoogleUserProfile(
                id = tokenInfo.sub ?: "goog-${tokenInfo.email.hashCode()}",
                email = tokenInfo.email,
                name = tokenInfo.name ?: tokenInfo.email.substringBefore("@"),
                picture = tokenInfo.picture
            )
        } catch (e: Exception) {
            logger.error("Google ID Token verification failed due to network exception: {}", e.message, e)
            return null
        }
    }

    /**
     * Exchanges a temporary Google OAuth 2.0 authorization code for user profile details.
     * Completes standard web flow loops.
     */
    fun exchangeCodeForProfile(code: String, redirectUri: String): GoogleUserProfile? {
        try {
            logger.info("Exchanging auth code with Google server for security tokens, redirectUri={}", redirectUri)
            val requestBodyValues = mapOf(
                "code" to code,
                "client_id" to clientId,
                "client_secret" to clientSecret,
                "redirect_uri" to redirectUri,
                "grant_type" to "authorization_code"
            )

            val urlEncodedBody = requestBodyValues.map { (key, value) ->
                "${URLEncoder.encode(key, StandardCharsets.UTF_8.toString())}=${URLEncoder.encode(value, StandardCharsets.UTF_8.toString())}"
            }.joinToString("&")

            val request = HttpRequest.newBuilder()
                .uri(URI.create("https://oauth2.googleapis.com/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(urlEncodedBody))
                .build()

            val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
            if (response.statusCode() != 200) {
                logger.error("Google Exchange endpoint returned error code {}: {}", response.statusCode(), response.body())
                return null
            }

            val exchangeResponse = json.decodeFromString<GoogleTokenExchangeResponse>(response.body())
            val idToken = exchangeResponse.id_token
            if (idToken != null) {
                return verifyIdToken(idToken)
            }

            val accessToken = exchangeResponse.access_token
            if (accessToken != null) {
                return fetchProfileWithAccessToken(accessToken)
            }

            logger.error("Exchange response returned success but lacks id_token and access_token")
            return null
        } catch (e: Exception) {
            logger.error("Custom OAuth code exchange failed: {}", e.message, e)
            return null
        }
    }

    private fun fetchProfileWithAccessToken(accessToken: String): GoogleUserProfile? {
        try {
            logger.info("Resolving userprofile using Access Token bearer credentials...")
            val request = HttpRequest.newBuilder()
                .uri(URI.create("https://www.googleapis.com/oauth2/v3/userinfo"))
                .header("Authorization", "Bearer $accessToken")
                .GET()
                .build()

            val response = httpClient.send(request, HttpResponse.BodyHandlers.ofString())
            if (response.statusCode() != 200) {
                logger.error("Google UserInfo returned error code {}: {}", response.statusCode(), response.body())
                return null
            }

            val tokenInfo = json.decodeFromString<GoogleTokenInfo>(response.body())
            if (tokenInfo.email == null) {
                return null
            }

            return GoogleUserProfile(
                id = tokenInfo.sub ?: "goog-${tokenInfo.email.hashCode()}",
                email = tokenInfo.email,
                name = tokenInfo.name ?: tokenInfo.email.substringBefore("@"),
                picture = tokenInfo.picture
            )
        } catch (e: Exception) {
            logger.error("Failed to query userinfo using active access token: {}", e.message, e)
            return null
        }
    }
}
