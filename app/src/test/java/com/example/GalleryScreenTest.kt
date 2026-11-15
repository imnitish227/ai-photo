package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.backend.StudioBackendFacade
import com.example.data.db.Creation
import com.example.ui.viewmodel.StudioViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GalleryScreenTest {

    @Test
    fun testSavingAndDeletingCreations() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        if (FirebaseApp.getApps(application).isEmpty()) {
            FirebaseApp.initializeApp(
                application,
                FirebaseOptions.Builder()
                    .setApplicationId("com.example.app")
                    .setProjectId("demo-no-project")
                    .setApiKey("fake-api-key")
                    .build()
            )
        }
        val viewModel = StudioViewModel(StudioBackendFacade.create(application))

        // Clear existing state / verify pre-requisites
        val initialList = viewModel.creations.value
        
        // Generate a small bitmap to save
        val bitmap = Bitmap.createBitmap(50, 50, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.RED)

        // Save a test creation
        viewModel.saveCreation(bitmap, "remover", "Clean background cutout")
        
        // Wait briefly for disk write and database insert
        kotlinx.coroutines.delay(800)

        val updatedList = viewModel.creations.value
        assertTrue(updatedList.isNotEmpty())
        
        val savedCreation = updatedList.firstOrNull { it.toolType == "remover" }
        assertNotNull(savedCreation)
        assertEquals("remover", savedCreation?.toolType)
        assertEquals("Clean background cutout", savedCreation?.prompt)

        // Test deletion
        viewModel.deleteCreationFromStore(savedCreation!!)
        kotlinx.coroutines.delay(800)

        val deletedList = viewModel.creations.value
        assertTrue(deletedList.none { it.id == savedCreation.id })
    }

    @Test
    fun testSavingMultipleToolCreations() = runBlocking {
        val application = ApplicationProvider.getApplicationContext<Application>()
        if (FirebaseApp.getApps(application).isEmpty()) {
            FirebaseApp.initializeApp(
                application,
                FirebaseOptions.Builder()
                    .setApplicationId("com.example.app")
                    .setProjectId("demo-no-project")
                    .setApiKey("fake-api-key")
                    .build()
            )
        }
        val viewModel = StudioViewModel(StudioBackendFacade.create(application))

        val bitmap = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.GREEN)

        viewModel.saveCreation(bitmap, "remover", "cutout")
        viewModel.saveCreation(bitmap, "enhancer", "uhd")
        viewModel.saveCreation(bitmap, "generator", "glowing futuristic tower")

        kotlinx.coroutines.delay(1000)

        val list = viewModel.creations.value
        assertTrue(list.any { it.toolType == "remover" })
        assertTrue(list.any { it.toolType == "enhancer" })
        assertTrue(list.any { it.toolType == "generator" })

        // Validate local filtering logic works identically to UI
        val removerOnly = list.filter { it.toolType == "remover" }
        val enhancerOnly = list.filter { it.toolType == "enhancer" }
        val generatorOnly = list.filter { it.toolType == "generator" }

        assertTrue(removerOnly.isNotEmpty())
        assertTrue(enhancerOnly.isNotEmpty())
        assertTrue(generatorOnly.isNotEmpty())
    }
}
