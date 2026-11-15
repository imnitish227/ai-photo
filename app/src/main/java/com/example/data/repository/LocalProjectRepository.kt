package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import androidx.room.withTransaction
import com.example.data.db.AppDatabase
import com.example.data.db.Creation
import com.example.data.db.CreationDao
import com.example.data.db.ProjectHistory
import com.example.data.db.ProjectHistoryDao
import com.example.data.db.Usage
import com.example.data.db.UsageDao
import com.example.util.FileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Offline Room Repository abstracting Creation, ProjectHistory, and Usage DAOs
 * plus local file persistence from the ViewModel and UI layer.
 */
class LocalProjectRepository(
    private val appContext: Context,
    private val database: AppDatabase,
    private val creationDao: CreationDao = database.creationDao(),
    private val projectHistoryDao: ProjectHistoryDao = database.projectHistoryDao(),
    private val usageDao: UsageDao = database.usageDao()
) {
    val allCreations: Flow<List<Creation>> = creationDao.observeAllCreations()
    val allProjects: Flow<List<ProjectHistory>> = projectHistoryDao.observeAllProjects()
    val projectCount: Flow<Int> = projectHistoryDao.observeProjectCount()
    val totalOfflineBytes: Flow<Long> = projectHistoryDao.observeTotalOfflineBytes()

    fun observeCreationsByTool(toolType: String): Flow<List<Creation>> =
        creationDao.observeCreationsByTool(toolType)

    fun observeProjectsByTool(toolType: String): Flow<List<ProjectHistory>> =
        projectHistoryDao.observeProjectsByTool(toolType)

    fun searchProjects(query: String): Flow<List<ProjectHistory>> =
        if (query.isBlank()) allProjects else projectHistoryDao.searchProjects(query.trim())

    suspend fun getAllCreationsSnapshot(): List<Creation> = withContext(Dispatchers.IO) {
        creationDao.getAllCreations()
    }

    suspend fun getAllProjectsSnapshot(): List<ProjectHistory> = withContext(Dispatchers.IO) {
        projectHistoryDao.getAllProjectsSnapshot()
    }

    /**
     * Persists a processed output bitmap (and optional original source bitmap) locally for offline
     * access, inserting both a Gallery [Creation] and a detailed [ProjectHistory] entry.
     */
    suspend fun saveProcessedPhotoProject(
        bitmap: Bitmap,
        toolType: String,
        prompt: String = "",
        title: String = "",
        engineName: String = "",
        parametersSummary: String = "",
        sourceBitmap: Bitmap? = null
    ): List<Creation> = withContext(Dispatchers.IO) {
        val uniqueId = UUID.randomUUID().toString().take(8)
        val outputFileName = "creation_${toolType}_$uniqueId.png"
        val outputFile = FileManager.saveBitmapToStorage(appContext, bitmap, outputFileName)

        val sourceFile = if (sourceBitmap != null) {
            FileManager.saveBitmapToStorage(
                appContext,
                sourceBitmap,
                "source_${toolType}_$uniqueId.png"
            )
        } else {
            null
        }

        if (outputFile != null) {
            val now = System.currentTimeMillis()
            val resolvedTitle = title.trim().ifBlank { defaultProjectTitle(toolType, prompt) }
            val resolvedEngine = engineName.trim().ifBlank { defaultEngineForTool(toolType) }
            val resolvedParams = parametersSummary.trim().ifBlank { defaultParamsForTool(toolType) }
            val bytes = outputFile.length() + (sourceFile?.length() ?: 0L)

            database.withTransaction {
                val insertedCreationId = creationDao.insertCreation(
                    Creation(
                        filePath = outputFile.absolutePath,
                        prompt = prompt,
                        toolType = toolType,
                        timestamp = now
                    )
                ).toInt()

                projectHistoryDao.insertProject(
                    ProjectHistory(
                        title = resolvedTitle,
                        toolType = toolType,
                        engineName = resolvedEngine,
                        parametersSummary = resolvedParams,
                        promptOrNotes = prompt,
                        sourceFilePath = sourceFile?.absolutePath,
                        outputFilePath = outputFile.absolutePath,
                        creationId = insertedCreationId,
                        widthPx = bitmap.width,
                        heightPx = bitmap.height,
                        fileSizeBytes = bytes,
                        isPinned = false,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
        }
        creationDao.getAllCreations()
    }

    /**
     * Persists a non-bitmap project entry (e.g., an offline voice transcription record)
     * in the local Room [ProjectHistory] table.
     */
    suspend fun saveNoteProject(
        title: String,
        toolType: String,
        engineName: String,
        parametersSummary: String,
        promptOrNotes: String
    ): Long = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        projectHistoryDao.insertProject(
            ProjectHistory(
                title = title.trim().ifBlank { defaultProjectTitle(toolType, promptOrNotes) },
                toolType = toolType,
                engineName = engineName,
                parametersSummary = parametersSummary,
                promptOrNotes = promptOrNotes,
                sourceFilePath = null,
                outputFilePath = null,
                creationId = null,
                widthPx = 0,
                heightPx = 0,
                fileSizeBytes = promptOrNotes.toByteArray(Charsets.UTF_8).size.toLong(),
                isPinned = false,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun toggleProjectPinned(project: ProjectHistory) = withContext(Dispatchers.IO) {
        projectHistoryDao.setPinned(
            projectId = project.id,
            pinned = !project.isPinned,
            updatedAt = System.currentTimeMillis()
        )
    }

    suspend fun updateProjectDetails(projectId: Long, title: String, notes: String) =
        withContext(Dispatchers.IO) {
            projectHistoryDao.updateProjectDetails(
                projectId = projectId,
                title = title.trim().ifBlank { "Untitled Project" },
                notes = notes.trim(),
                updatedAt = System.currentTimeMillis()
            )
        }

    suspend fun deleteCreation(creation: Creation): List<Creation> = withContext(Dispatchers.IO) {
        try {
            val file = File(creation.filePath)
            if (file.exists()) {
                file.delete()
            }
            database.withTransaction {
                creationDao.deleteCreation(creation)
                projectHistoryDao.deleteByCreationId(creation.id)
            }
        } catch (_: Exception) {
        }
        creationDao.getAllCreations()
    }

    suspend fun deleteProject(project: ProjectHistory) = withContext(Dispatchers.IO) {
        try {
            project.outputFilePath?.let { path ->
                val f = File(path)
                if (f.exists()) f.delete()
            }
            project.sourceFilePath?.let { path ->
                val f = File(path)
                if (f.exists()) f.delete()
            }
            database.withTransaction {
                project.creationId?.let { cid -> creationDao.deleteCreationById(cid) }
                projectHistoryDao.deleteProject(project)
            }
        } catch (_: Exception) {
        }
    }

    // --- Tool Daily Usage Persistence ---

    suspend fun refreshDailyUsages(toolTypes: List<String>): Map<String, Int> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val oneDayMillis = 24L * 60L * 60L * 1000L
            val counts = mutableMapOf<String, Int>()
            for (type in toolTypes) {
                val usage = usageDao.getUsage(type)
                val count = if (usage != null && now - usage.lastResetTime <= oneDayMillis) {
                    usage.count
                } else {
                    usageDao.saveUsage(Usage(type, 0, now))
                    0
                }
                counts[type] = count
            }
            counts
        }

    suspend fun recordToolUsage(tool: String, newCount: Int) = withContext(Dispatchers.IO) {
        usageDao.saveUsage(Usage(tool, newCount, System.currentTimeMillis()))
    }

    suspend fun resetDailyUsages(toolTypes: List<String>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        for (type in toolTypes) {
            usageDao.saveUsage(Usage(type, 0, now))
        }
    }

    private fun defaultProjectTitle(toolType: String, prompt: String): String {
        val snippet = prompt.trim().take(28)
        return when (toolType) {
            "remover" -> if (snippet.isNotEmpty()) snippet else "Background Cutout"
            "enhancer" -> if (snippet.isNotEmpty()) snippet else "Photo Enhancement"
            "generator" -> if (snippet.isNotEmpty()) snippet else "AI Art Project"
            "transcribe" -> if (snippet.isNotEmpty()) snippet else "Voice Transcript"
            "studio3d" -> if (snippet.isNotEmpty()) snippet else "3D PBR Render"
            else -> if (snippet.isNotEmpty()) snippet else "Studio Project"
        }
    }

    private fun defaultEngineForTool(toolType: String): String = when (toolType) {
        "remover" -> "Studio Cutout"
        "enhancer" -> "Photo Enhancer"
        "generator" -> "gemini-nano-banana-2.1"
        "transcribe" -> "gemini-3.5-transcribe"
        "studio3d" -> "Three.js WebGL"
        else -> "AI Photo Studio"
    }

    private fun defaultParamsForTool(toolType: String): String = when (toolType) {
        "remover" -> "Transparent PNG"
        "enhancer" -> "UHD Detail Pass"
        "generator" -> "AI Synthesis"
        "transcribe" -> "Audio Transcript"
        "studio3d" -> "PBR Stage Snapshot"
        else -> "Offline Project"
    }
}
