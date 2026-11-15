package com.example

import android.app.Application
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.backend.StudioBackendFacade
import com.example.backend.ai.FirebaseAiService
import com.example.ui.viewmodel.AiImageUiState
import com.example.ui.viewmodel.StudioViewModel
import com.example.ui.viewmodel.TranscribeUiState
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GeminiImageGeneratorTest {

    private fun ensureFirebaseAndViewModel(): StudioViewModel {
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
        return StudioViewModel(StudioBackendFacade.create(application))
    }

    @Test
    fun blankPromptRejectsWithoutMockFallback() = runBlocking {
        val service = FirebaseAiService()
        val result = runCatching {
            service.generateImage(prompt = "   ", style = "Realistic", aspectRatio = "1:1")
        }
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun emptyAudioRejectsCleanlyForTranscribe() = runBlocking {
        val service = FirebaseAiService()
        val result = runCatching {
            service.transcribeAudio(audioBytes = ByteArray(0))
        }
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun viewModelInitialAiStatesAndCrossToolHandoffsWork() {
        val viewModel = ensureFirebaseAndViewModel()

        assertEquals(AiImageUiState.Idle, viewModel.aiImageUiState.value)
        assertEquals(TranscribeUiState.Idle, viewModel.transcribeUiState.value)

        viewModel.queuePromptForImageStudio("Neon cyber camera on wet studio floor")
        assertEquals("Neon cyber camera on wet studio floor", viewModel.consumePendingGeneratorPrompt())
        assertNull(viewModel.consumePendingGeneratorPrompt())

        val sampleBmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        viewModel.queueBitmapForImageEdit(sampleBmp)
        assertEquals(sampleBmp, viewModel.consumePendingEditBitmap())
        assertNull(viewModel.consumePendingEditBitmap())
    }
}
