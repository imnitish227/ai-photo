package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.features.remover.OnDeviceRemover
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OnDeviceRemoverTest {

    @Test
    fun testOnDeviceBackgroundRemovalGracefulExecution() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        
        // Create a 20x20 blue bitmap with a white pixel at (0,0) as background
        val bitmap = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLUE)
        bitmap.setPixel(0, 0, Color.WHITE)

        // Process the bitmap
        val output = OnDeviceRemover.removeBackground(context, bitmap)

        assertNotNull(output)
        assertEquals(bitmap.width, output.width)
        assertEquals(bitmap.height, output.height)
        
        // Assert that the pixel color at (1,1) is transparent due to fallback background color removal matching (0,0) within tolerance
        val backgroundPixelColor = output.getPixel(0, 0)
        assertEquals(Color.TRANSPARENT, backgroundPixelColor)
    }
}
