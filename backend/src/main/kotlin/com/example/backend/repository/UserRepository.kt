package com.example.backend.repository

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Clean enterprise-level Representation of User Profile context.
 */
@Serializable
data class UserProfile(
    val id: String,
    val email: String,
    val name: String,
    val tier: String, // "STANDARD", "PREMIUM", "VIP"
    val apiKey: String, // Individual routing key used to bypass or scale rate limiting
    val dailyLimitOverride: Int? = null
)

/**
 * Interface representing the Repository Pattern for querying and maintaining
 * User Account states and authorization configurations.
 */
interface IUserRepository {
    fun getUserById(id: String): UserProfile?
    fun getUserByApiKey(apiKey: String): UserProfile?
    fun getUserByEmail(email: String): UserProfile?
    fun registerNewUser(profile: UserProfile): Boolean
    fun registerNewUserWithPassword(profile: UserProfile, passwordPlain: String): Boolean
    fun verifyPassword(email: String, passwordPlain: String): UserProfile?
    fun updateUserTier(id: String, newTier: String): Boolean
    fun authenticateToken(token: String): UserProfile?
    fun getAllUsers(): List<UserProfile>
}
