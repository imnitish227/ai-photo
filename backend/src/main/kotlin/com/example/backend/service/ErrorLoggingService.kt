package com.example.backend.service

import com.example.backend.repository.IErrorLoggingRepository
import com.example.backend.repository.ErrorLogDto
import org.slf4j.LoggerFactory

/**
 * Standard enterprise interface for central error tracking and management.
 */
interface IErrorLoggingService {
    suspend fun recordError(
        userId: String?,
        errorCode: String,
        errorMessage: String,
        requestPrompt: String? = null,
        requestStyle: String? = null,
        clientIp: String? = null
    ): ErrorLogDto

    suspend fun getRecentErrors(limit: Int = 100): List<ErrorLogDto>
    suspend fun clearHistory(): Boolean
}

/**
 * Enterprise implementation integrating DB persistence and standard console SLF4J tracking.
 */
class ErrorLoggingService(
    private val errorRepo: IErrorLoggingRepository
) : IErrorLoggingService {

    private val logger = LoggerFactory.getLogger(ErrorLoggingService::class.java)

    override suspend fun recordError(
        userId: String?,
        errorCode: String,
        errorMessage: String,
        requestPrompt: String?,
        requestStyle: String?,
        clientIp: String?
    ): ErrorLogDto {
        // 1. Console diagnostics output matching standard deployment criteria
        logger.error(
            "AI_IMAGE_STUDIO_ERROR: Code=[{}], Message=[{}], User=[{}], Prompt=[{}], IP=[{}]",
            errorCode,
            errorMessage,
            userId ?: "Guest/Unauthenticated",
            requestPrompt ?: "N/A",
            clientIp ?: "Unknown"
        )

        // 2. Persist cleanly to modern diagnostic Store
        return try {
            errorRepo.logError(
                userId = userId,
                errorCode = errorCode,
                errorMessage = errorMessage,
                requestPrompt = requestPrompt,
                requestStyle = requestStyle,
                clientIp = clientIp
            )
        } catch (dbEx: Exception) {
            logger.error("CRITICAL: Failed to save error log in database!", dbEx)
            ErrorLogDto(
                userId = userId,
                errorCode = errorCode,
                errorMessage = errorMessage,
                requestPrompt = requestPrompt,
                requestStyle = requestStyle,
                clientIp = clientIp,
                timestamp = System.currentTimeMillis()
            )
        }
    }

    override suspend fun getRecentErrors(limit: Int): List<ErrorLogDto> {
        return errorRepo.getRecentErrors(limit)
    }

    override suspend fun clearHistory(): Boolean {
        logger.warn("CLEARED: Request received to flush full AI Image Studio error log databases.")
        return errorRepo.clearAllErrors()
    }
}
