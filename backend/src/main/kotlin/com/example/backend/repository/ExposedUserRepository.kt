package com.example.backend.repository

import com.example.backend.database.Users
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction

/**
 * High-performance database-driven implementation of [IUserRepository] using JetBrains Exposed.
 */
class ExposedUserRepository : IUserRepository {

    init {
        // Automatically pre-populate seeds on SQLite initialization
        if (getAllUsers().isEmpty()) {
            seedInitialAccounts()
        }
    }

    private fun seedInitialAccounts() {
        val seeds = listOf(
            UserProfile(
                id = "usr-standard-01",
                email = "user@example.com",
                name = "Standard Artist",
                tier = "STANDARD",
                apiKey = "sk-std-5e925c"
            ),
            UserProfile(
                id = "usr-premium-02",
                email = "premium@example.com",
                name = "Premium Creator",
                tier = "PREMIUM",
                apiKey = "sk-prem-9c228a"
            ),
            UserProfile(
                id = "usr-vip-03",
                email = "nitishyadav.sst1@gmail.com", // Admin profile matching requesting User Context!
                name = "Nitish Yadav",
                tier = "VIP",
                apiKey = "sk-vip-aistudio"
            )
        )
        seeds.forEach { registerNewUserWithPassword(it, "password123") }
    }

    private fun ResultRow.toUserProfile() = UserProfile(
        id = this[Users.id],
        email = this[Users.email],
        name = this[Users.name],
        tier = this[Users.tier],
        apiKey = this[Users.apiKey],
        dailyLimitOverride = this[Users.dailyLimitOverride]
    )

    override fun getUserById(id: String): UserProfile? = transaction {
        Users.select { Users.id eq id }
            .map { it.toUserProfile() }
            .singleOrNull()
    }

    override fun getUserByApiKey(apiKey: String): UserProfile? = transaction {
        Users.select { Users.apiKey eq apiKey }
            .map { it.toUserProfile() }
            .singleOrNull()
    }

    override fun getUserByEmail(email: String): UserProfile? = transaction {
        Users.select { Users.email eq email }
            .map { it.toUserProfile() }
            .singleOrNull()
    }

    override fun registerNewUser(profile: UserProfile): Boolean = transaction {
        val exists = Users.select { (Users.id eq profile.id) or (Users.apiKey eq profile.apiKey) or (Users.email eq profile.email) }.any()
        if (exists) {
            false
        } else {
            Users.insert {
                it[id] = profile.id
                it[email] = profile.email
                it[name] = profile.name
                it[tier] = profile.tier
                it[apiKey] = profile.apiKey
                it[password] = null
                it[dailyLimitOverride] = profile.dailyLimitOverride
            }
            true
        }
    }

    override fun registerNewUserWithPassword(profile: UserProfile, passwordPlain: String): Boolean = transaction {
        val exists = Users.select { (Users.id eq profile.id) or (Users.apiKey eq profile.apiKey) or (Users.email eq profile.email) }.any()
        if (exists) {
            false
        } else {
            val hashed = com.example.backend.security.PasswordUtils.hashPassword(passwordPlain)
            Users.insert {
                it[id] = profile.id
                it[email] = profile.email
                it[name] = profile.name
                it[tier] = profile.tier
                it[apiKey] = profile.apiKey
                it[password] = hashed
                it[dailyLimitOverride] = profile.dailyLimitOverride
            }
            true
        }
    }

    override fun verifyPassword(email: String, passwordPlain: String): UserProfile? = transaction {
        val hashed = com.example.backend.security.PasswordUtils.hashPassword(passwordPlain)
        Users.select { (Users.email eq email) and (Users.password eq hashed) }
            .map { it.toUserProfile() }
            .singleOrNull()
    }

    override fun updateUserTier(id: String, newTier: String): Boolean = transaction {
        val updatedRows = Users.update({ Users.id eq id }) {
            it[tier] = newTier
        }
        updatedRows > 0
    }

    override fun authenticateToken(token: String): UserProfile? {
        val cleaned = token.removePrefix("Bearer ").trim()
        return getUserByApiKey(cleaned) ?: getAllUsers().firstOrNull { it.apiKey == cleaned || it.id == cleaned }
    }

    override fun getAllUsers(): List<UserProfile> = transaction {
        Users.selectAll().map { it.toUserProfile() }
    }
}
