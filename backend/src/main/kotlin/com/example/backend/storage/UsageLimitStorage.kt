package com.example.backend.storage

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/**
 * Interface representing local persistent storage for Tracking and Enforcing
 * Daily Usage Limits.
 */
interface IUsageLimitStorage {
    fun checkAndIncrementUsage(userId: String, actionLimit: Int): Boolean
    fun getUsageCount(userId: String): Int
    fun resetUsage(userId: String)
}
