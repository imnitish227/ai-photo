package com.example.backend.security

import java.security.MessageDigest

/**
 * Pure JVM static helper to perform fast and safe password hashing using SHA-256.
 */
object PasswordUtils {
    fun hashPassword(password: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(password.toByteArray(Charsets.UTF_8))
        return hashBytes.joinToString("") { "%02x".format(it) }
    }
}
