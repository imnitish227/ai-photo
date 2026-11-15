package com.example.backend.repository

import com.example.backend.database.DatabaseFactory.dbQuery
import com.example.backend.database.ErrorLogs
import org.jetbrains.exposed.sql.*
import kotlinx.serialization.Serializable

@Serializable
data class ErrorLogDto(
    val id: Int? = null,
    val userId: String?,
    val errorCode: String,
    val errorMessage: String,
    val requestPrompt: String?,
    val requestStyle: String?,
    val clientIp: String?,
    val timestamp: Long
)

interface IErrorLoggingRepository {
    suspend fun logError(
        userId: String?,
        errorCode: String,
        errorMessage: String,
        requestPrompt: String?,
        requestStyle: String?,
        clientIp: String?
    ): ErrorLogDto

    suspend fun getRecentErrors(limit: Int = 100): List<ErrorLogDto>
    suspend fun clearAllErrors(): Boolean
}

class ExposedErrorLoggingRepository : IErrorLoggingRepository {
    
    override suspend fun logError(
        userId: String?,
        errorCode: String,
        errorMessage: String,
        requestPrompt: String?,
        requestStyle: String?,
        clientIp: String?
    ): ErrorLogDto = dbQuery {
        val now = System.currentTimeMillis()
        val insertStatement = ErrorLogs.insert {
            it[ErrorLogs.userId] = userId
            it[ErrorLogs.errorCode] = errorCode
            it[ErrorLogs.errorMessage] = errorMessage
            it[ErrorLogs.requestPrompt] = requestPrompt
            it[ErrorLogs.requestStyle] = requestStyle
            it[ErrorLogs.clientIp] = clientIp
            it[ErrorLogs.timestamp] = now
        }
        
        val insertedId = insertStatement[ErrorLogs.id]
        ErrorLogDto(
            id = insertedId,
            userId = userId,
            errorCode = errorCode,
            errorMessage = errorMessage,
            requestPrompt = requestPrompt,
            requestStyle = requestStyle,
            clientIp = clientIp,
            timestamp = now
        )
    }

    override suspend fun getRecentErrors(limit: Int): List<ErrorLogDto> = dbQuery {
        ErrorLogs.selectAll()
            .orderBy(ErrorLogs.id to SortOrder.DESC)
            .limit(limit)
            .map {
                ErrorLogDto(
                    id = it[ErrorLogs.id],
                    userId = it[ErrorLogs.userId],
                    errorCode = it[ErrorLogs.errorCode],
                    errorMessage = it[ErrorLogs.errorMessage],
                    requestPrompt = it[ErrorLogs.requestPrompt],
                    requestStyle = it[ErrorLogs.requestStyle],
                    clientIp = it[ErrorLogs.clientIp],
                    timestamp = it[ErrorLogs.timestamp]
                )
            }
    }

    override suspend fun clearAllErrors(): Boolean = dbQuery {
        ErrorLogs.deleteAll() > 0
    }
}
