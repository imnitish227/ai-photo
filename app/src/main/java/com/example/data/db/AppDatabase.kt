package com.example.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "creations")
data class Creation(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val filePath: String,
    val prompt: String,
    val toolType: String, // "remover", "enhancer", "generator", "studio3d"
    val timestamp: Long
)

@Entity(
    tableName = "project_history",
    indices = [
        Index(value = ["toolType"]),
        Index(value = ["updatedAt"]),
        Index(value = ["isPinned"])
    ]
)
data class ProjectHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val toolType: String, // "remover", "enhancer", "generator", "transcribe", "studio3d"
    val engineName: String, // "On-Device", "Photoroom API", "gemini-nano-banana-2.1", "gemini-3.5-transcribe", "Three.js WebGL"
    val parametersSummary: String,
    val promptOrNotes: String = "",
    val sourceFilePath: String? = null,
    val outputFilePath: String? = null,
    val creationId: Int? = null,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val fileSizeBytes: Long = 0L,
    val isPinned: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "usages")
data class Usage(
    @PrimaryKey val toolType: String, // "remover", "enhancer", "generator", "transcribe"
    val count: Int,
    val lastResetTime: Long
)

@Dao
interface CreationDao {
    @Query("SELECT * FROM creations ORDER BY timestamp DESC")
    fun observeAllCreations(): Flow<List<Creation>>

    @Query("SELECT * FROM creations WHERE toolType = :toolType ORDER BY timestamp DESC")
    fun observeCreationsByTool(toolType: String): Flow<List<Creation>>

    @Query("SELECT * FROM creations ORDER BY timestamp DESC")
    suspend fun getAllCreations(): List<Creation>

    @Query("SELECT * FROM creations WHERE id = :id LIMIT 1")
    suspend fun getCreationById(id: Int): Creation?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCreation(creation: Creation): Long

    @Delete
    suspend fun deleteCreation(creation: Creation)

    @Query("DELETE FROM creations WHERE id = :id")
    suspend fun deleteCreationById(id: Int)
}

@Dao
interface ProjectHistoryDao {
    @Query("SELECT * FROM project_history ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAllProjects(): Flow<List<ProjectHistory>>

    @Query("SELECT * FROM project_history WHERE toolType = :toolType ORDER BY isPinned DESC, updatedAt DESC")
    fun observeProjectsByTool(toolType: String): Flow<List<ProjectHistory>>

    @Query(
        """
        SELECT * FROM project_history
        WHERE title LIKE '%' || :query || '%'
           OR promptOrNotes LIKE '%' || :query || '%'
           OR parametersSummary LIKE '%' || :query || '%'
           OR engineName LIKE '%' || :query || '%'
        ORDER BY isPinned DESC, updatedAt DESC
        """
    )
    fun searchProjects(query: String): Flow<List<ProjectHistory>>

    @Query("SELECT COUNT(*) FROM project_history")
    fun observeProjectCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(fileSizeBytes), 0) FROM project_history")
    fun observeTotalOfflineBytes(): Flow<Long>

    @Query("SELECT * FROM project_history ORDER BY isPinned DESC, updatedAt DESC")
    suspend fun getAllProjectsSnapshot(): List<ProjectHistory>

    @Query("SELECT * FROM project_history WHERE id = :projectId LIMIT 1")
    suspend fun getProjectById(projectId: Long): ProjectHistory?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectHistory): Long

    @Update
    suspend fun updateProject(project: ProjectHistory)

    @Query("UPDATE project_history SET isPinned = :pinned, updatedAt = :updatedAt WHERE id = :projectId")
    suspend fun setPinned(projectId: Long, pinned: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE project_history SET title = :title, promptOrNotes = :notes, updatedAt = :updatedAt WHERE id = :projectId")
    suspend fun updateProjectDetails(
        projectId: Long,
        title: String,
        notes: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Delete
    suspend fun deleteProject(project: ProjectHistory)

    @Query("DELETE FROM project_history WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: Long)

    @Query("DELETE FROM project_history WHERE creationId = :creationId")
    suspend fun deleteByCreationId(creationId: Int)
}

@Dao
interface UsageDao {
    @Query("SELECT * FROM usages")
    fun observeAllUsages(): Flow<List<Usage>>

    @Query("SELECT * FROM usages WHERE toolType = :toolType")
    suspend fun getUsage(toolType: String): Usage?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveUsage(usage: Usage)
}

@Database(
    entities = [Creation::class, ProjectHistory::class, Usage::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun creationDao(): CreationDao
    abstract fun projectHistoryDao(): ProjectHistoryDao
    abstract fun usageDao(): UsageDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `project_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `toolType` TEXT NOT NULL,
                        `engineName` TEXT NOT NULL,
                        `parametersSummary` TEXT NOT NULL,
                        `promptOrNotes` TEXT NOT NULL,
                        `sourceFilePath` TEXT,
                        `outputFilePath` TEXT,
                        `creationId` INTEGER,
                        `widthPx` INTEGER NOT NULL,
                        `heightPx` INTEGER NOT NULL,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_project_history_toolType` ON `project_history` (`toolType`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_project_history_updatedAt` ON `project_history` (`updatedAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_project_history_isPinned` ON `project_history` (`isPinned`)")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "ai_photo_studio_db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
