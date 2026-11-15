package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.features.enhancer.OnDevicePhotoEnhancer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OnDevicePhotoEnhancerTest {

    @Test
    fun testOnDeviceEnhancerUpscalesByDoubleDirectly() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        
        // Create a 10x12 blue bitmap
        val bitmap = Bitmap.createBitmap(10, 12, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLUE)

        val enhancer = OnDevicePhotoEnhancer()
        val processed = enhancer.enhanceImage(context, bitmap, "Medium")

        assertNotNull(processed)
        // Verify 2x super-resolution upscaling dimensions
        assertEquals(20, processed.width)
        assertEquals(24, processed.height)
    }
}
