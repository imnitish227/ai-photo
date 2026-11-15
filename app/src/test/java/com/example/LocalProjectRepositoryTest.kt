package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.backend.StudioBackendFacade
import com.example.data.db.AppDatabase
import com.example.data.repository.LocalProjectRepository
import com.example.ui.viewmodel.StudioViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalProjectRepositoryTest {

    private fun setupApp(): Application {
        val application = ApplicationProvider.getApplicationContext<Application>()
        if (FirebaseApp.getApps(application).isEmpty()) {
            FirebaseApp.initializeApp(
                application,
                FirebaseOptions.Builder()
                    .setApplicationId("com.aistudio.aiphotostudio.vjtwpx")
                    .setProjectId("demo-no-project")
                    .setApiKey("fake-api-key")
                    .build()
            )
        }
        return application
    }

    @Test
    fun saveProcessedPhotoPersistsCreationAndProjectHistoryWithOfflineFiles() = runBlocking {
        val app = setupApp()
        val db = AppDatabase.getDatabase(app)
        val repository = LocalProjectRepository(appContext = app, database = db)

        val sourceBmp = Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLUE)
        }
        val outputBmp = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.CYAN)
        }

        repository.saveProcessedPhotoProject(
            bitmap = outputBmp,
            toolType = "enhancer",
            prompt = "Crisp portrait relight",
            title = "Studio Portrait Pass",
            engineName = "Photoroom API",
            parametersSummary = "Mode: Auto Relight • Slow Upscale: true",
            sourceBitmap = sourceBmp
        )

        val creations = repository.allCreations.first()
        val projects = repository.allProjects.first()

        val savedCreation = creations.firstOrNull { it.toolType == "enhancer" && it.prompt == "Crisp portrait relight" }
        assertNotNull(savedCreation)
        assertTrue(File(savedCreation!!.filePath).exists())

        val savedProject = projects.firstOrNull { it.title == "Studio Portrait Pass" }
        assertNotNull(savedProject)
        assertEquals("Photoroom API", savedProject!!.engineName)
        assertEquals(64, savedProject.widthPx)
        assertEquals(48, savedProject.heightPx)
        assertTrue(savedProject.fileSizeBytes > 0L)
        assertNotNull(savedProject.outputFilePath)
        assertNotNull(savedProject.sourceFilePath)
        assertTrue(File(savedProject.outputFilePath!!).exists())
        assertTrue(File(savedProject.sourceFilePath!!).exists())

        // Pin, update details, and search
        repository.toggleProjectPinned(savedProject)
        val pinned = repository.allProjects.first().first { it.id == savedProject.id }
        assertTrue(pinned.isPinned)

        repository.updateProjectDetails(pinned.id, "Pinned UHD Portrait", "Offline verified note")
        val searched = repository.searchProjects("Pinned UHD").first()
        assertTrue(searched.any { it.id == pinned.id && it.promptOrNotes == "Offline verified note" })

        // Delete removes DB records and offline files cleanly
        repository.deleteProject(searched.first { it.id == pinned.id })
        val remaining = repository.allProjects.first()
        assertFalse(remaining.any { it.id == pinned.id })
        assertFalse(File(savedProject.outputFilePath!!).exists())
        assertFalse(File(savedProject.sourceFilePath!!).exists())
    }

    @Test
    fun viewModelReopensOfflineProjectAndPersistsNoteProject() = runBlocking {
        val app = setupApp()
        val backend = StudioBackendFacade.create(app)
        val viewModel = StudioViewModel(backend)

        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.MAGENTA)
        }
        viewModel.saveCreation(
            bitmap = bmp,
            tool = "generator",
            prompt = "Cyberpunk skyline",
            title = "Neon Skyline",
            engineName = "gemini-nano-banana-2.1",
            parametersSummary = "Mode: Create • Style: Cyberpunk • Aspect: 1:1"
        )
        delay(600)

        val project = viewModel.projectHistory.value.firstOrNull { it.title == "Neon Skyline" }
        assertNotNull(project)

        val reopened = viewModel.loadOfflineProjectForEditing(project!!)
        assertTrue(reopened)
        assertNotNull(viewModel.consumePendingEditBitmap())
        assertEquals("Cyberpunk skyline", viewModel.consumePendingGeneratorPrompt())

        // Clean up
        viewModel.deleteProjectFromHistory(project)
        delay(300)
    }
}
