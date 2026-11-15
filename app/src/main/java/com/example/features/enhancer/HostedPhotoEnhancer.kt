package com.example.features.enhancer

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.delay

class HostedPhotoEnhancer : PhotoEnhancer {
    override suspend fun enhanceImage(context: Context, input: Bitmap, level: String): Bitmap {
        // Simulates the API latency of a hosted super-resolution endpoint
        // and delegates processing to the on-device engine.
        // This makes the enhancer engines beautifully swappable in code.
        delay(1200)
        val onDevice = OnDevicePhotoEnhancer()
        return onDevice.enhanceImage(context, input, level)
    }
}
