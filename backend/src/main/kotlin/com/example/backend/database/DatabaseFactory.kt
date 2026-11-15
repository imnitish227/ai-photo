package com.example.backend.database

import org.jetbrains.exposed.sql.Database
import org.jetbrains.exposed.sql.SchemaUtils
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.transactions.transaction
import java.io.File
import org.jetbrains.exposed.sql.transactions.TransactionManager
import java.sql.Connection

// Database Table Definitions using Exposed DSL
object Users : Table("users") {
    val id = varchar("id", 50)
    val email = varchar("email", 100)
    val name = varchar("name", 100)
    val tier = varchar("tier", 50)
    val apiKey = varchar("api_key", 100)
    val password = varchar("password", 100).nullable()
    val dailyLimitOverride = integer("daily_limit_override").nullable()

    override val primaryKey = PrimaryKey(id)
}

object UsageLimits : Table("usage_limits") {
    val userId = varchar("user_id", 50)
    val date = varchar("date", 10) // YYYY-MM-DD
    val count = integer("count")

    override val primaryKey = PrimaryKey(userId, date)
}

object ErrorLogs : Table("error_logs") {
    val id = integer("id").autoIncrement()
    val userId = varchar("user_id", 50).nullable()
    val errorCode = varchar("error_code", 50)
    val errorMessage = text("error_message")
    val requestPrompt = text("request_prompt").nullable()
    val requestStyle = varchar("request_style", 50).nullable()
    val clientIp = varchar("client_ip", 50).nullable()
    val timestamp = long("timestamp")

    override val primaryKey = PrimaryKey(id)
}

/**
 * Singleton factory of Database connections and transactions for sqlite.
 */
object DatabaseFactory {
    fun init(dbFile: File) {
        val dbParent = dbFile.parentFile
        if (dbParent != null && !dbParent.exists()) {
            dbParent.mkdirs()
        }

        // Initialize SQLite Connection
        Database.connect(
            url = "jdbc:sqlite:${dbFile.absolutePath}",
            driver = "org.sqlite.JDBC"
        )

        // sqlite-specific transaction isolation config
        TransactionManager.manager.defaultIsolationLevel = Connection.TRANSACTION_SERIALIZABLE

        // Perform Schema Migrations inside transaction block
        transaction {
            SchemaUtils.create(Users, UsageLimits, ErrorLogs)
        }
    }

    /**
     * Helper to run queries inside a transaction with standard transaction block context.
     */
    suspend fun <T> dbQuery(block: suspend () -> T): T =
        org.jetbrains.exposed.sql.transactions.experimental.newSuspendedTransaction {
            block()
        }
}
