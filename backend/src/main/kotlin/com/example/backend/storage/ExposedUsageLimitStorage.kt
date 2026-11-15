package com.example.backend.storage

import com.example.backend.database.UsageLimits
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.transactions.transaction
import java.time.LocalDate

/**
 * Enterprise database-backed local usage limit storage using JetBrains Exposed.
 */
class ExposedUsageLimitStorage : IUsageLimitStorage {

    override fun checkAndIncrementUsage(userId: String, actionLimit: Int): Boolean = transaction {
        val today = LocalDate.now().toString()
        val existing = UsageLimits.select { (UsageLimits.userId eq userId) and (UsageLimits.date eq today) }
            .singleOrNull()

        if (existing == null) {
            if (actionLimit > 0) {
                UsageLimits.insert {
                    it[UsageLimits.userId] = userId
                    it[UsageLimits.date] = today
                    it[UsageLimits.count] = 1
                }
                true
            } else {
                false
            }
        } else {
            val currentCount = existing[UsageLimits.count]
            if (currentCount < actionLimit) {
                UsageLimits.update({ (UsageLimits.userId eq userId) and (UsageLimits.date eq today) }) {
                    it[count] = currentCount + 1
                }
                true
            } else {
                false
            }
        }
    }

    override fun getUsageCount(userId: String): Int = transaction {
        val today = LocalDate.now().toString()
        UsageLimits.select { (UsageLimits.userId eq userId) and (UsageLimits.date eq today) }
            .map { it[UsageLimits.count] }
            .singleOrNull() ?: 0
    }

    override fun resetUsage(userId: String): Unit = transaction {
        val today = LocalDate.now().toString()
        UsageLimits.deleteWhere { (UsageLimits.userId eq userId) and (UsageLimits.date eq today) }
        UsageLimits.insert {
            it[UsageLimits.userId] = userId
            it[UsageLimits.date] = today
            it[UsageLimits.count] = 0
        }
    }
}
