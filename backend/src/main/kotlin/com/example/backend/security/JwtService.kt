package com.example.backend.security

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import java.util.Date

/**
 * Service to generate and verify JSON Web Tokens (JWT) for secure user sessions.
 */
class JwtService {
    val secret = "super-secret-key-12345678-ai-studio-image-gen"
    val issuer = "aistudio-backend"
    val audience = "aistudio-clients"
    val validityInMs = 36_000_000 // 10 hours

    /**
     * Generates a valid JSON Web Token containing core session claims: userId, email, and tier.
     */
    fun generateToken(userId: String, email: String, tier: String): String {
        return JWT.create()
            .withAudience(audience)
            .withIssuer(issuer)
            .withClaim("userId", userId)
            .withClaim("email", email)
            .withClaim("tier", tier)
            .withExpiresAt(Date(System.currentTimeMillis() + validityInMs))
            .sign(Algorithm.HMAC256(secret))
    }

    /**
     * Prepares the JWT verifier to decrypt and authenticate incoming tokens.
     */
    fun makeVerifier() = JWT
        .require(Algorithm.HMAC256(secret))
        .withAudience(audience)
        .withIssuer(issuer)
        .build()
}
